package fr.kawamind.application.specification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.kawamind.application.jira.ImportJiraIssue;
import fr.kawamind.application.jira.TicketTextEditing;
import fr.kawamind.domain.consent.ConsentService;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.jira.JiraIssue;
import fr.kawamind.domain.jira.LinkedJiraTicket;
import fr.kawamind.domain.jira.TicketTextEdit;
import fr.kawamind.domain.session.ImplementationStatus;
import fr.kawamind.support.JiraWorld;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** T020 (037) : une proposition de texte acceptée devient le texte du ticket. */
class AcceptTicketTextTest {

    static final String EDITED = "Les clients paient leur panier par carte bancaire ou par virement immédiat.";

    final JiraWorld w = new JiraWorld().configureJira().grant(ConsentService.JIRA);
    TicketTextEditing editing;
    TicketTextProposals proposals;
    AcceptTicketText accept;
    UUID story;
    String text;

    @BeforeEach
    void setUp() {
        ImportJiraIssue importer = new ImportJiraIssue(w.tracker, w.jira, w.markup, w.llm, w.policy, w.sessions,
                w.projects, w.versions, w.tickets, w.clock, w.ids);
        w.tracker.issues.put("PAY-4", new JiraIssue("PAY-4", "Paiement en ligne",
                "wiki:Les clients doivent pouvoir payer leur panier en ligne par carte bancaire.", JiraWorld.JIRA_T0));
        story = importer.asIs("PAY-4").session().id();
        editing = new TicketTextEditing(w.sessions, w.versions, w.tickets, w.textEdits, w.clock, w.ids);
        proposals = new TicketTextProposals((b, a, l1, l2) -> "diff", w.ids, w.clock);
        accept = new AcceptTicketText(editing, proposals);
        text = editing.current(story).text();
    }

    @Test
    void appliqueeDepuisLaDiscussion() {
        UUID conversation = UUID.randomUUID();
        TicketTextProposals.Proposal p = proposals.propose(story, text, EDITED, "Virement",
                TicketTextProposals.Origin.DISCUSSION, conversation, null);
        LinkedJiraTicket t = accept.accept(story, p.id());
        assertThat(t.importedText()).isEqualTo(EDITED);
        assertThat(t.syncState()).isEqualTo(LinkedJiraTicket.SyncState.LOCAL_AHEAD);
        assertThat(w.textEdits.latest(story, 1)).singleElement().satisfies(e -> {
            assertThat(e.origin()).isEqualTo(TicketTextEdit.Origin.AI);
            assertThat(e.conversationId()).isEqualTo(conversation);
        });
        assertThat(proposals.find(story, p.id())).isEmpty();
    }

    @Test
    void appliqueeDepuisUneSeance() {
        UUID interview = UUID.randomUUID();
        TicketTextProposals.Proposal p = proposals.propose(story, text, EDITED, null,
                TicketTextProposals.Origin.INTERVIEW, null, interview);
        accept.accept(story, p.id());
        assertThat(w.textEdits.latest(story, 1)).singleElement().satisfies(e -> {
            assertThat(e.origin()).isEqualTo(TicketTextEdit.Origin.INTERVIEW);
            assertThat(e.interviewId()).isEqualTo(interview);
        });
    }

    @Test
    void refuseeSiLeTexteAChangeEntreTemps() {
        TicketTextProposals.Proposal p = proposals.propose(story, text, EDITED, null,
                TicketTextProposals.Origin.DISCUSSION, null, null);
        editing.apply(story, "Autre texte retouché par la personne entre-temps.", TicketTextEdit.Origin.MANUAL, null,
                null);
        assertThatThrownBy(() -> accept.accept(story, p.id())).isInstanceOfSatisfying(DomainException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.STALE_PROPOSAL));
        assertThat(proposals.find(story, p.id())).isPresent();
    }

    @Test
    void expireeOuInconnue() {
        TicketTextProposals.Proposal p = proposals.propose(story, text, EDITED, null,
                TicketTextProposals.Origin.DISCUSSION, null, null);
        w.clock.advance(Duration.ofMinutes(31));
        assertThatThrownBy(() -> accept.accept(story, p.id())).isInstanceOfSatisfying(DomainException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
        assertThatThrownBy(() -> accept.accept(story, UUID.randomUUID())).isInstanceOf(DomainException.class);
    }

    @Test
    void storyImplementeeVerrouillee() {
        TicketTextProposals.Proposal p = proposals.propose(story, text, EDITED, null,
                TicketTextProposals.Origin.DISCUSSION, null, null);
        new fr.kawamind.application.session.ChangeStatus(w.sessions, w.clock).run(story, ImplementationStatus.IMPLEMENTED,
                false);
        assertThatThrownBy(() -> accept.accept(story, p.id())).isInstanceOfSatisfying(DomainException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.SPECIFICATION_LOCKED));
    }
}
