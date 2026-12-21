package fr.kawamind.application.conversation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.kawamind.application.conversation.TurnEvents.Event;
import fr.kawamind.application.jira.ImportJiraIssue;
import fr.kawamind.application.jira.TicketTextEditing;
import fr.kawamind.application.session.ChangeStatus;
import fr.kawamind.application.specification.OperationRegistry;
import fr.kawamind.application.specification.TicketTextProposals;
import fr.kawamind.domain.consent.ConsentService;
import fr.kawamind.domain.conversation.ConversationMessage;
import fr.kawamind.domain.conversation.MessageRole;
import fr.kawamind.domain.conversation.MessageState;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.jira.JiraIssue;
import fr.kawamind.domain.port.ModelCapacities;
import fr.kawamind.domain.port.TicketTextLlm;
import fr.kawamind.domain.session.ImplementationStatus;
import fr.kawamind.domain.session.Need;
import fr.kawamind.domain.session.Session;
import fr.kawamind.support.InMemoryConversations;
import fr.kawamind.support.InMemorySpecificationDiscussions;
import fr.kawamind.support.JiraWorld;
import fr.kawamind.support.ScriptedConversationLlm;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** T022 (037, US1) : la discussion d'une story pas encore rédigée propose un texte de ticket retouché. */
class ProposeTicketTextTest {

    static final String EDITED = "Les clients paient leur panier en ligne par carte bancaire ou par virement immédiat.";

    final JiraWorld w = new JiraWorld().configureJira().grant(ConsentService.JIRA).grant(ConsentService.COPILOT);
    final InMemoryConversations conversations = new InMemoryConversations();
    final InMemorySpecificationDiscussions links = new InMemorySpecificationDiscussions();
    final OperationRegistry operations = new OperationRegistry();
    final TurnEvents events = new TurnEvents(w.clock);
    final List<TicketTextLlm.Request> requests = new ArrayList<>();
    final List<TicketTextLlm.Revision> revisions = new ArrayList<>();
    final TicketTextLlm llm = request -> {
        requests.add(request);
        return revisions.removeFirst();
    };
    TicketTextEditing editing;
    TicketTextProposals proposals;
    DiscussSpecification discussions;
    ProposeRevision propose;
    UUID story;
    UUID cid;

    @BeforeEach
    void setUp() {
        ImportJiraIssue importer = new ImportJiraIssue(w.tracker, w.jira, w.markup, w.llm, w.policy, w.sessions,
                w.projects, w.versions, w.tickets, w.clock, w.ids);
        w.tracker.issues.put("PAY-4", new JiraIssue("PAY-4", "Paiement en ligne",
                "wiki:Les clients doivent pouvoir payer leur panier en ligne par carte bancaire.", JiraWorld.JIRA_T0));
        story = importer.asIs("PAY-4").session().id();
        editing = new TicketTextEditing(w.sessions, w.versions, w.tickets, w.textEdits, w.clock, w.ids);
        proposals = new TicketTextProposals((b, a, l1, l2) -> "-" + b + "\n+" + a, w.ids, w.clock);
        discussions = new DiscussSpecification(w.sessions, w.versions, conversations, links, w.clock, w.ids);
        propose = new ProposeRevision(w.sessions, w.versions, conversations, discussions,
                fr.kawamind.application.knowledge.SessionKnowledge.sheetOnly(w.projects), new ScriptedConversationLlm(),
                ModelCapacities.UNKNOWN, w.policy, operations, events, w.proposals, w.clock, w.ids, Runnable::run)
                .withTicketText(new ProposeTicketText(editing, llm, proposals));
        cid = discussions.open(story).conversationId();
    }

    void said(String question, String answer) {
        int n = conversations.messages(cid).size();
        conversations.saveMessage(ConversationMessage.user(w.ids.next(), cid, n + 1, question, w.clock.now()));
        conversations.saveMessage(ConversationMessage.agentStarted(w.ids.next(), cid, n + 2, w.clock.now())
                .withText(answer).finished(MessageState.COMPLETE, false));
    }

    Event.Done run() {
        List<Event> seen = new ArrayList<>();
        UUID turn = propose.propose(cid).turnId();
        events.subscribe(turn, seen::add);
        return (Event.Done) seen.getLast();
    }

    @Test
    void proposeUnTexteRetouche() {
        said("Ajoute le paiement par virement.", "Entendu.");
        revisions.add(new TicketTextLlm.Revision(true, EDITED, "Ajoute le virement."));

        Event.Done done = run();

        assertThat(done.unchanged()).isFalse();
        assertThat(done.proposalKind()).isEqualTo(Event.ProposalKind.TICKET_TEXT);
        TicketTextProposals.Proposal p = proposals.find(story, done.proposalId()).orElseThrow();
        assertThat(p.text()).isEqualTo(EDITED);
        assertThat(p.summary()).isEqualTo("Ajoute le virement.");
        assertThat(p.conversationId()).isEqualTo(cid);
        assertThat(p.origin()).isEqualTo(TicketTextProposals.Origin.DISCUSSION);
        assertThat(p.stale(editing.current(story).hash())).isFalse();
        TicketTextLlm.Request request = requests.getFirst();
        assertThat(request.text()).isEqualTo(editing.current(story).text());
        assertThat(request.title()).isEqualTo("Paiement en ligne");
        assertThat(request.discussion()).extracting(l -> l.role()).containsExactly(MessageRole.USER, MessageRole.AGENT);
        assertThat(request.decisions()).isNull();
        // rien n'est appliqué tant que la proposition n'est pas acceptée
        assertThat(w.textEdits.latest(story, 5)).isEmpty();
        assertThat(w.proposals.find(story, done.proposalId())).isEmpty();
        assertThat(operations.running(cid)).isFalse();
    }

    @Test
    void rienAChanger() {
        said("Le texte est-il clair ?", "Oui.");
        revisions.add(new TicketTextLlm.Revision(false, "", "La discussion ne demande aucun changement."));
        Event.Done done = run();
        assertThat(done.unchanged()).isTrue();
        assertThat(done.reason()).isEqualTo("La discussion ne demande aucun changement.");
        assertThat(done.proposalId()).isNull();
    }

    @Test
    void texteIdentiqueVautRienAChanger() {
        said("Relis.", "Relu.");
        revisions.add(new TicketTextLlm.Revision(true, editing.current(story).text(), "Relu."));
        assertThat(run().unchanged()).isTrue();
    }

    @Test
    void texteVideOuTropLongEnErreur() {
        said("Vide le texte.", "Non.");
        revisions.add(new TicketTextLlm.Revision(true, "  ", "Vidé."));
        List<Event> seen = new ArrayList<>();
        events.subscribe(propose.propose(cid).turnId(), seen::add);
        assertThat(seen.getLast()).isInstanceOfSatisfying(Event.Error.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.LLM_INVALID_OUTPUT.name()));

        revisions.add(new TicketTextLlm.Revision(true, "x".repeat(100_001), "Long."));
        List<Event> again = new ArrayList<>();
        events.subscribe(propose.propose(cid).turnId(), again::add);
        assertThat(again.getLast()).isInstanceOf(Event.Error.class);
    }

    @Test
    void consentementEtVerrou() {
        said("Ajoute le virement.", "Entendu.");
        new ChangeStatus(w.sessions, w.clock).run(story, ImplementationStatus.IMPLEMENTED, false);
        assertThatThrownBy(() -> propose.propose(cid)).isInstanceOfSatisfying(DomainException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.SPECIFICATION_LOCKED));
    }

    @Test
    void storyLocaleNonRedigeeToujoursRefusee() {
        Session local = Session.start(w.ids.next(), fr.kawamind.domain.project.Project.DEFAULT_ID,
                Need.of(JiraWorld.NEED), null, w.clock.now());
        w.sessions.save(local, fr.kawamind.domain.question.Questionnaire.empty());
        UUID other = discussions.open(local.id()).conversationId();
        conversations.saveMessage(ConversationMessage.user(w.ids.next(), other, 1, "Ajoute le suivi.", w.clock.now()));
        assertThatThrownBy(() -> propose.propose(other)).isInstanceOfSatisfying(DomainException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.VALIDATION_FAILED));
    }

    @Test
    void changementsReleveSurLeTexteDuTicket() {
        said("Ajoute le virement.", "Entendu.");
        ScriptedConversationLlm scripted = new ScriptedConversationLlm();
        propose = new ProposeRevision(w.sessions, w.versions, conversations, discussions,
                fr.kawamind.application.knowledge.SessionKnowledge.sheetOnly(w.projects), scripted,
                ModelCapacities.UNKNOWN, w.policy, operations, events, w.proposals, w.clock, w.ids, Runnable::run)
                .withTicketText(new ProposeTicketText(editing, llm, proposals));
        propose.changes(cid);
        assertThat(scripted.changesRequests.getFirst().currentMarkdown()).isEqualTo(editing.current(story).text());
    }
}
