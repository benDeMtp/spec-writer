package fr.kawamind.application.jira;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.kawamind.application.session.ChangeStatus;
import fr.kawamind.domain.consent.ConsentService;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.jira.JiraIssue;
import fr.kawamind.domain.jira.LinkedJiraTicket;
import fr.kawamind.domain.jira.TicketTextEdit;
import fr.kawamind.domain.session.ImplementationStatus;
import fr.kawamind.domain.specification.SpecificationVersion;
import fr.kawamind.domain.specification.Specs;
import fr.kawamind.domain.specification.VersionOrigin;
import fr.kawamind.support.JiraWorld;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** T006 (037, R1) : le texte d'un ticket repris tel quel, retouché dans l'outil. */
class TicketTextEditingTest {

    static final String DESCRIPTION = "wiki:Les clients doivent pouvoir payer leur panier en ligne par carte bancaire.";
    static final String EDITED = "Les clients doivent pouvoir payer leur panier en ligne par carte bancaire ou par "
            + "virement immédiat.";

    final JiraWorld w = new JiraWorld().configureJira().grant(ConsentService.JIRA);
    TicketTextEditing editing;
    UUID story;

    @BeforeEach
    void setUp() {
        ImportJiraIssue importer = new ImportJiraIssue(w.tracker, w.jira, w.markup, w.llm, w.policy, w.sessions,
                w.projects, w.versions, w.tickets, w.clock, w.ids);
        w.tracker.issues.put("PAY-4", new JiraIssue("PAY-4", "Paiement en ligne", DESCRIPTION, JiraWorld.JIRA_T0));
        story = importer.asIs("PAY-4").session().id();
        editing = new TicketTextEditing(w.sessions, w.versions, w.tickets, w.textEdits, w.clock, w.ids);
    }

    @Test
    void texteCourant() {
        TicketTextEditing.Current c = editing.current(story);
        assertThat(c.ticket().importedText()).isEqualTo(DESCRIPTION.substring(5));
        assertThat(c.hash()).isEqualTo(TicketTextEdit.hash(DESCRIPTION.substring(5)));
    }

    @Test
    void retoucheAppliqueeHistoriseeEtBesoinSuivi() {
        UUID conversation = UUID.randomUUID();
        LinkedJiraTicket t = editing.apply(story, EDITED, TicketTextEdit.Origin.AI, conversation, null);
        assertThat(t.importedText()).isEqualTo(EDITED);
        assertThat(t.syncState()).isEqualTo(LinkedJiraTicket.SyncState.LOCAL_AHEAD);
        assertThat(w.tickets.findBySession(story).orElseThrow().importedText()).isEqualTo(EDITED);
        assertThat(w.sessions.find(story).orElseThrow().need().text()).isEqualTo(EDITED);
        assertThat(w.textEdits.latest(story, 5)).singleElement().satisfies(e -> {
            assertThat(e.origin()).isEqualTo(TicketTextEdit.Origin.AI);
            assertThat(e.before()).isEqualTo(DESCRIPTION.substring(5));
            assertThat(e.after()).isEqualTo(EDITED);
            assertThat(e.conversationId()).isEqualTo(conversation);
        });
        assertThat(w.llm.calls()).isZero();
        assertThat(w.tracker.writes).isEmpty();
    }

    @Test
    void texteTropCourtPourUnBesoinGardeLeBesoin() {
        String before = w.sessions.find(story).orElseThrow().need().text();
        editing.apply(story, "Payer.", TicketTextEdit.Origin.MANUAL, null, null);
        assertThat(w.tickets.findBySession(story).orElseThrow().importedText()).isEqualTo("Payer.");
        assertThat(w.sessions.find(story).orElseThrow().need().text()).isEqualTo(before);
    }

    @Test
    void storyRedigeeNonLieeOuInconnue() {
        w.versions.save(new SpecificationVersion(UUID.randomUUID(), story, 1, Specs.valid(), "h", VersionOrigin.GENERATED,
                "# Paiement", w.clock.now()));
        assertThatThrownBy(() -> editing.current(story)).isInstanceOfSatisfying(DomainException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.TICKET_TEXT_UNAVAILABLE));
        assertThatThrownBy(() -> editing.apply(story, EDITED, TicketTextEdit.Origin.MANUAL, null, null))
                .isInstanceOfSatisfying(DomainException.class,
                        e -> assertThat(e.code()).isEqualTo(ErrorCode.TICKET_TEXT_UNAVAILABLE));
        assertThatThrownBy(() -> editing.current(UUID.randomUUID())).isInstanceOfSatisfying(DomainException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
    }

    @Test
    void storyImplementeeVerrouillee() {
        new ChangeStatus(w.sessions, w.clock).run(story, ImplementationStatus.IMPLEMENTED, false);
        assertThatThrownBy(() -> editing.apply(story, EDITED, TicketTextEdit.Origin.MANUAL, null, null))
                .isInstanceOfSatisfying(DomainException.class,
                        e -> assertThat(e.code()).isEqualTo(ErrorCode.SPECIFICATION_LOCKED));
        assertThat(w.textEdits.rows).isEmpty();
    }

    // ---------- T008 : saisie directe ----------

    @Test
    void saisieDirecteSurLeTexteCourant() {
        String base = editing.current(story).hash();
        editing.edit(story, EDITED, base);
        assertThat(w.textEdits.latest(story, 5)).singleElement()
                .satisfies(e -> assertThat(e.origin()).isEqualTo(TicketTextEdit.Origin.MANUAL));
    }

    @Test
    void saisiePartieDUnTextePerimeOuVide() {
        String base = editing.current(story).hash();
        editing.edit(story, EDITED, base);
        assertThatThrownBy(() -> editing.edit(story, EDITED + " Encore.", base))
                .isInstanceOfSatisfying(DomainException.class,
                        e -> assertThat(e.code()).isEqualTo(ErrorCode.STALE_PROPOSAL));
        String now = editing.current(story).hash();
        assertThatThrownBy(() -> editing.edit(story, "  ", now)).isInstanceOfSatisfying(DomainException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.VALIDATION_FAILED));
        assertThat(w.textEdits.rows).hasSize(1);
    }
}
