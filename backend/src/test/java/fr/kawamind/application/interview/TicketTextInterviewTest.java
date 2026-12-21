package fr.kawamind.application.interview;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.kawamind.application.conversation.DiscussSpecification;
import fr.kawamind.application.conversation.ProposeRevision;
import fr.kawamind.application.conversation.ProposeTicketText;
import fr.kawamind.application.conversation.TurnEvents;
import fr.kawamind.application.conversation.TurnEvents.Event;
import fr.kawamind.application.jira.ImportJiraIssue;
import fr.kawamind.application.jira.TicketTextEditing;
import fr.kawamind.application.specification.AcceptTicketText;
import fr.kawamind.application.specification.OperationRegistry;
import fr.kawamind.application.specification.TicketTextProposals;
import fr.kawamind.domain.consent.ConsentService;
import fr.kawamind.domain.conversation.MessageRole;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.interview.InterviewPoint;
import fr.kawamind.domain.interview.Walkthrough;
import fr.kawamind.domain.jira.JiraIssue;
import fr.kawamind.domain.jira.TicketTextEdit;
import fr.kawamind.domain.port.ModelCapacities;
import fr.kawamind.domain.port.TicketTextLlm;
import fr.kawamind.domain.question.Questionnaire;
import fr.kawamind.domain.session.Need;
import fr.kawamind.domain.session.Session;
import fr.kawamind.domain.specification.Anchor;
import fr.kawamind.support.InMemoryConversations;
import fr.kawamind.support.InMemoryInterviews;
import fr.kawamind.support.InMemorySpecificationDiscussions;
import fr.kawamind.support.JiraWorld;
import fr.kawamind.support.ScriptedConversationLlm;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** T033, T035 (037, US4, R6) : séance de relecture du texte du ticket d'une story pas encore rédigée. */
class TicketTextInterviewTest {

    static final String DESCRIPTION = "wiki:h2. Contexte\nLes clients paient leur panier en ligne.\n"
            + "h2. Règles\nPaiement par carte bancaire uniquement.";
    static final String TEXT = "## Contexte\nLes clients paient leur panier en ligne.\n"
            + "## Règles\nPaiement par carte bancaire uniquement.";

    final JiraWorld w = new JiraWorld().configureJira().grant(ConsentService.JIRA).grant(ConsentService.COPILOT);
    final InMemoryInterviews interviews = new InMemoryInterviews();
    final InMemoryConversations conversations = new InMemoryConversations();
    final OperationRegistry operations = new OperationRegistry();
    final TurnEvents events = new TurnEvents(w.clock);
    final List<TicketTextLlm.Request> requests = new ArrayList<>();
    TicketTextEditing editing;
    TicketTextProposals proposals;
    RunInterview run;
    PrepareInterview prepare;
    InterviewRevision revision;
    UUID story;

    @BeforeEach
    void setUp() {
        ImportJiraIssue importer = new ImportJiraIssue(w.tracker, w.jira, w.markup, w.llm, w.policy, w.sessions,
                w.projects, w.versions, w.tickets, w.clock, w.ids);
        w.tracker.issues.put("PAY-4", new JiraIssue("PAY-4", "Paiement en ligne", DESCRIPTION, JiraWorld.JIRA_T0));
        story = importer.asIs("PAY-4").session().id();
        editing = new TicketTextEditing(w.sessions, w.versions, w.tickets, w.textEdits, w.clock, w.ids);
        // le texte de travail, retouché pour ne pas dépendre de la conversion du wiki
        editing.apply(story, TEXT, TicketTextEdit.Origin.MANUAL, null, null);
        proposals = new TicketTextProposals((b, a, l1, l2) -> "diff", w.ids, w.clock);
        run = new RunInterview(interviews, w.sessions, w.versions, operations, w.clock, w.ids).withTicketText(editing);
        prepare = new PrepareInterview(interviews, w.sessions, w.versions, operations, run, w.clock, w.ids)
                .withTicketText(editing);
        DiscussSpecification discussions = new DiscussSpecification(w.sessions, w.versions, conversations,
                new InMemorySpecificationDiscussions(), w.clock, w.ids);
        TicketTextLlm llm = request -> {
            requests.add(request);
            return new TicketTextLlm.Revision(true, TEXT.replace("uniquement", "ou par virement"), "Ajoute le virement.");
        };
        ProposeRevision propose = new ProposeRevision(w.sessions, w.versions, conversations, discussions,
                fr.kawamind.application.knowledge.SessionKnowledge.sheetOnly(w.projects), new ScriptedConversationLlm(),
                ModelCapacities.UNKNOWN, w.policy, operations, events, w.proposals, w.clock, w.ids, Runnable::run, null,
                interviews).withTicketText(new ProposeTicketText(editing, llm, proposals));
        revision = new InterviewRevision(interviews, w.sessions, w.versions, conversations, discussions, propose,
                w.policy, w.clock, w.ids);
    }

    static void refused(Runnable call, ErrorCode code) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(DomainException.class, e -> assertThat(e.code()).isEqualTo(code));
    }

    UUID started() {
        UUID id = prepare.prepare(w.sessions.find(story).orElseThrow().projectId(),
                List.of(new PrepareInterview.Choice(story, Set.of())), List.of("Julie M.")).interview().id();
        prepare.start(id, null);
        return id;
    }

    @Test
    void preparerEtDemarrerSurLeTexteDuTicket() {
        UUID id = started();
        var spec = interviews.specs(id).getFirst();
        assertThat(spec.version()).isZero();
        assertThat(spec.ticketText()).isEqualTo(TEXT);
        RunInterview.View v = run.view(id);
        assertThat(v.specs()).singleElement().satisfies(s -> {
            assertThat(s.read()).isNull();
            assertThat(s.ticketText()).isEqualTo(TEXT);
        });
        assertThat(v.walkthrough().stops()).extracting(Walkthrough.Stop::label)
                .containsExactly("Passage 1 — Contexte", "Passage 2 — Règles");
        // l'instantané reste : une retouche après le démarrage ne change pas la séance
        editing.apply(story, "Autre texte du ticket, retouché pendant la séance.", TicketTextEdit.Origin.MANUAL,
                null, null);
        assertThat(run.view(id).walkthrough().stops()).hasSize(2);
    }

    @Test
    void exclusionsRefuseesSurUnTexteDeTicket() {
        UUID project = w.sessions.find(story).orElseThrow().projectId();
        refused(() -> prepare.prepare(project, List.of(new PrepareInterview.Choice(story, Set.of("H-01"))), List.of()),
                ErrorCode.VALIDATION_FAILED);
    }

    @Test
    void storyLocaleSansVersionToujoursRefusee() {
        Session local = Session.start(w.ids.next(), fr.kawamind.domain.project.Project.DEFAULT_ID,
                Need.of(JiraWorld.NEED), null, w.clock.now());
        w.sessions.save(local, Questionnaire.empty());
        refused(() -> prepare.prepare(local.projectId(), List.of(new PrepareInterview.Choice(local.id(), Set.of())),
                List.of()), ErrorCode.VALIDATION_FAILED);
    }

    @Test
    void pointsSurLesPassages() {
        UUID id = started();
        run.savePoint(id, null, new RunInterview.PointInput(story, new Anchor("P-02", null, false),
                InterviewPoint.Origin.REMARK, null, "Ajouter le virement", InterviewPoint.Outcome.CHANGE, null, null,
                null, "carte bancaire uniquement"));
        refused(() -> run.savePoint(id, null, new RunInterview.PointInput(story, new Anchor("P-09", null, false),
                InterviewPoint.Origin.REMARK, null, "x", null, null, null, null)), ErrorCode.VALIDATION_FAILED);
        refused(() -> run.savePoint(id, null, new RunInterview.PointInput(story, new Anchor("UC-01", null, false),
                InterviewPoint.Origin.REMARK, null, "x", null, null, null, null)), ErrorCode.VALIDATION_FAILED);
        refused(() -> run.savePoint(id, null, new RunInterview.PointInput(story, new Anchor("P-01", null, false),
                InterviewPoint.Origin.ASSUMPTION, "H-01", "", InterviewPoint.Outcome.CONFIRMED, null, null, null)),
                ErrorCode.VALIDATION_FAILED);
        assertThat(run.view(id).walkthrough().stops().get(1).items()).hasSize(1);
        run.finish(id);
        assertThat(run.report(id).text()).contains("Passage 2 — Règles").contains("Ajouter le virement");
    }

    @Test
    void revisionProposeLeTexteRetoucheEtSonAcceptationEstNotee() {
        UUID id = started();
        run.savePoint(id, null, new RunInterview.PointInput(story, new Anchor("P-02", null, false),
                InterviewPoint.Origin.REMARK, null, "Ajouter le virement", InterviewPoint.Outcome.CHANGE, null, null,
                null));
        run.finish(id);
        assertThat(revision.unavailable(interviews.find(id).orElseThrow(), story, interviews.points(id), null))
                .isEmpty();

        List<Event> seen = new ArrayList<>();
        InterviewRevision.Started s = revision.propose(id, story);
        events.subscribe(s.turnId(), seen::add);

        Event.Done done = (Event.Done) seen.getLast();
        assertThat(done.proposalKind()).isEqualTo(Event.ProposalKind.TICKET_TEXT);
        var message = conversations.messages(s.conversationId()).getLast();
        assertThat(message.role()).isEqualTo(MessageRole.USER);
        assertThat(message.text()).contains("Passage 2 — Règles — à modifier : Ajouter le virement");
        assertThat(requests.getFirst().discussion()).extracting(l -> l.text())
                .anySatisfy(t -> assertThat(t).contains("Passage 2 — Règles"));
        TicketTextProposals.Proposal p = proposals.find(story, done.proposalId()).orElseThrow();
        assertThat(p.origin()).isEqualTo(TicketTextProposals.Origin.INTERVIEW);
        assertThat(p.interviewId()).isEqualTo(id);

        new AcceptTicketText(editing, proposals).withInterviews(interviews).accept(story, p.id());
        assertThat(interviews.specs(id).getFirst().appliedVersion()).isZero();
        assertThat(revision.unavailable(interviews.find(id).orElseThrow(), story, interviews.points(id), 0))
                .contains("Révision appliquée au texte du ticket.");
    }
}
