package fr.kawamind.application.jira;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.kawamind.application.session.ChangeStatus;
import fr.kawamind.domain.consent.ConsentService;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.jira.ConflictDetector;
import fr.kawamind.domain.jira.ConflictResolution;
import fr.kawamind.domain.jira.JiraIssue;
import fr.kawamind.domain.jira.LinkedJiraTicket;
import fr.kawamind.domain.jira.TicketTextEdit;
import fr.kawamind.domain.session.ImplementationStatus;
import fr.kawamind.support.JiraWorld;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** T013 (037, US2, R5) : envoi dans Jira du texte retouché d'un ticket repris tel quel. */
class PushTicketTextTest {

    static final String DESCRIPTION = "wiki:Les clients doivent pouvoir payer leur panier en ligne par carte bancaire.";
    static final String EDITED = "Les clients doivent pouvoir payer leur panier en ligne par carte ou par virement.";
    static final String IN_JIRA = "wiki:Les clients paient leur panier par carte, par virement ou en trois fois.";

    final JiraWorld w = new JiraWorld().configureJira().grant(ConsentService.JIRA);
    TicketTextEditing editing;
    PushTicketText push;
    UUID story;

    @BeforeEach
    void setUp() {
        TicketReferences references = new TicketReferences(w.watches, w.markup, w.clock);
        ImportJiraIssue importer = new ImportJiraIssue(w.tracker, w.jira, w.markup, w.llm, w.policy, w.sessions,
                w.projects, w.versions, w.tickets, w.clock, w.ids).withReferences(references);
        w.tracker.issues.put("PAY-4", new JiraIssue("PAY-4", "Paiement en ligne", DESCRIPTION, JiraWorld.JIRA_T0));
        story = importer.asIs("PAY-4").session().id();
        editing = new TicketTextEditing(w.sessions, w.versions, w.tickets, w.textEdits, w.clock, w.ids);
        push = new PushTicketText(w.tracker, w.jira, w.markup, w.tickets, editing, w.clock).withReferences(references)
                .withDiff(w.diff);
        editing.apply(story, EDITED, TicketTextEdit.Origin.MANUAL, null, null);
    }

    void changedInJira() {
        w.tracker.issues.put("PAY-4", new JiraIssue("PAY-4", "Paiement en ligne", IN_JIRA,
                JiraWorld.JIRA_T0.plus(Duration.ofHours(1))));
    }

    @Test
    void envoiDuTexteRetouche() {
        PushTicketText.Outcome outcome = push.run(story, true, null);
        assertThat(outcome).isInstanceOf(PushTicketText.Pushed.class);
        assertThat(w.tracker.issues.get("PAY-4").description()).isEqualTo("wiki:" + EDITED);
        LinkedJiraTicket t = w.tickets.findBySession(story).orElseThrow();
        assertThat(t.syncState()).isEqualTo(LinkedJiraTicket.SyncState.IN_SYNC);
        assertThat(t.importedText()).isEqualTo(EDITED);
        assertThat(t.linkedVersionNumber()).isZero();
        assertThat(t.lastKnownDescriptionHash()).isEqualTo(ConflictDetector.hash("wiki:" + EDITED));
        assertThat(w.watches.find(story).orElseThrow().referenceText()).endsWith(EDITED);
        assertThat(w.llm.calls()).isZero();
    }

    @Test
    void ticketChangeDansJiraConflitAvecLeDiff() {
        changedInJira();
        PushTicketText.Outcome outcome = push.run(story, true, null);
        assertThat(outcome).isInstanceOfSatisfying(PushTicketText.Conflict.class, c -> {
            assertThat(c.jiraDescriptionMarkdown()).isEqualTo(IN_JIRA.substring(5));
            assertThat(c.localMarkdown()).isEqualTo(EDITED);
            assertThat(c.referenceKnown()).isTrue();
            assertThat(c.jiraDiff()).contains("Référence").contains("Jira");
        });
        assertThat(w.tracker.writes).isEmpty();
        assertThat(w.tickets.findBySession(story).orElseThrow().syncState())
                .isEqualTo(LinkedJiraTicket.SyncState.CONFLICT);
    }

    @Test
    void ecraserAvecLeTexteRetouche() {
        changedInJira();
        push.run(story, true, null);
        assertThat(push.run(story, true, ConflictResolution.OVERWRITE)).isInstanceOf(PushTicketText.Pushed.class);
        assertThat(w.tracker.issues.get("PAY-4").description()).isEqualTo("wiki:" + EDITED);
        assertThat(w.tickets.findBySession(story).orElseThrow().syncState())
                .isEqualTo(LinkedJiraTicket.SyncState.IN_SYNC);
    }

    @Test
    void reprendreLaVersionJiraSansModele() {
        changedInJira();
        push.run(story, true, null);
        assertThat(push.run(story, true, ConflictResolution.TAKE_JIRA)).isInstanceOf(PushTicketText.TakenFromJira.class);
        LinkedJiraTicket t = w.tickets.findBySession(story).orElseThrow();
        assertThat(t.importedText()).isEqualTo(IN_JIRA.substring(5));
        assertThat(t.syncState()).isEqualTo(LinkedJiraTicket.SyncState.IN_SYNC);
        assertThat(t.lastKnownUpdated()).isEqualTo(JiraWorld.JIRA_T0.plus(Duration.ofHours(1)));
        assertThat(w.textEdits.latest(story, 5).getFirst()).satisfies(e -> {
            assertThat(e.origin()).isEqualTo(TicketTextEdit.Origin.JIRA);
            assertThat(e.before()).isEqualTo(EDITED);
            assertThat(e.after()).isEqualTo(IN_JIRA.substring(5));
        });
        assertThat(w.tracker.writes).isEmpty();
        assertThat(w.llm.calls()).isZero();
    }

    @Test
    void integrerNonProposeConfirmationExigeeVerrou() {
        changedInJira();
        push.run(story, true, null);
        assertThatThrownBy(() -> push.run(story, true, ConflictResolution.INTEGRATE))
                .isInstanceOfSatisfying(DomainException.class,
                        e -> assertThat(e.code()).isEqualTo(ErrorCode.VALIDATION_FAILED));
        assertThatThrownBy(() -> push.run(story, false, null)).isInstanceOfSatisfying(DomainException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.VALIDATION_FAILED));
        new ChangeStatus(w.sessions, w.clock).run(story, ImplementationStatus.IMPLEMENTED, false);
        assertThatThrownBy(() -> push.run(story, true, ConflictResolution.OVERWRITE))
                .isInstanceOfSatisfying(DomainException.class,
                        e -> assertThat(e.code()).isEqualTo(ErrorCode.SPECIFICATION_LOCKED));
        assertThat(w.tracker.writes).isEmpty();
    }
}
