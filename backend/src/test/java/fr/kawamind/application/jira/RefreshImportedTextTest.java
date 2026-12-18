package fr.kawamind.application.jira;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.kawamind.domain.consent.ConsentService;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.jira.ConflictDetector;
import fr.kawamind.domain.jira.JiraIssue;
import fr.kawamind.domain.jira.LinkedJiraTicket;
import fr.kawamind.domain.knowledge.KnowledgeItem;
import fr.kawamind.domain.session.ImplementationStatus;
import fr.kawamind.application.session.ChangeStatus;
import fr.kawamind.domain.specification.SpecificationVersion;
import fr.kawamind.support.InMemoryKnowledgeIndex;
import fr.kawamind.support.JiraWorld;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** T015, T016 (026, R7) : ticket modifié depuis l'import d'une story non rédigée, et reprise de son texte. */
class RefreshImportedTextTest {

    static final String DESCRIPTION = "wiki:Les clients doivent pouvoir payer leur panier en ligne par carte bancaire.";
    static final String CHANGED = "wiki:Les clients doivent pouvoir payer leur panier en ligne par carte ou virement.";

    final JiraWorld w = new JiraWorld().configureJira().grant(ConsentService.JIRA);
    final InMemoryKnowledgeIndex index = new InMemoryKnowledgeIndex();
    RefreshImportedText refresh;
    UUID story;

    @BeforeEach
    void setUp() {
        ImportJiraIssue importer = new ImportJiraIssue(w.tracker, w.jira, w.markup, w.llm, w.policy, w.sessions,
                w.projects, w.versions, w.tickets, w.clock, w.ids);
        refresh = new RefreshImportedText(w.tracker, w.jira, w.markup, w.sessions, w.versions, w.tickets, index, w.clock);
        w.tracker.issues.put("PAY-4", new JiraIssue("PAY-4", "Paiement en ligne", DESCRIPTION, JiraWorld.JIRA_T0));
        story = importer.asIs("PAY-4").session().id();
    }

    void indexed(java.time.Instant updated) {
        LinkedJiraTicket t = w.tickets.findBySession(story).orElseThrow();
        index.save(KnowledgeItem.ticket(w.sessions.find(story).orElseThrow().projectId(), t.issueKey(), "Paiement",
                "", "À faire", "new", "Story", updated, updated), null, null);
    }

    @Test
    void changementVuDansLIndexJira() {
        LinkedJiraTicket t = w.tickets.findBySession(story).orElseThrow();
        assertThat(refresh.changed(story, t)).isFalse();
        indexed(JiraWorld.JIRA_T0);
        assertThat(refresh.changed(story, t)).isFalse();
        indexed(JiraWorld.JIRA_T0.plus(Duration.ofHours(1)));
        assertThat(refresh.changed(story, t)).isTrue();
        // un lien sans texte gardé (import avec rédaction) n'est pas concerné
        assertThat(refresh.changed(story, new LinkedJiraTicket(story, "PAY-4", "u", null, 1, JiraWorld.JIRA_T0, "h",
                JiraWorld.JIRA_T0, null, LinkedJiraTicket.SyncState.IN_SYNC))).isFalse();
    }

    /** 035 (R3) : l'import et la reprise du texte posent la référence. */
    @Test
    void importEtReprisePosentLaReference() {
        TicketReferences references = new TicketReferences(w.watches, w.markup, w.clock);
        ImportJiraIssue importer = new ImportJiraIssue(w.tracker, w.jira, w.markup, w.llm, w.policy, w.sessions,
                w.projects, w.versions, w.tickets, w.clock, w.ids).withReferences(references);
        w.tracker.issues.put("PAY-5", new JiraIssue("PAY-5", "Virement", DESCRIPTION, JiraWorld.JIRA_T0));
        UUID other = importer.asIs("PAY-5").session().id();
        assertThat(w.watches.find(other).orElseThrow().referenceText())
                .isEqualTo("# Virement\n\n" + DESCRIPTION.substring(5));

        w.tracker.issues.put("PAY-5", new JiraIssue("PAY-5", "Virement", CHANGED,
                JiraWorld.JIRA_T0.plus(Duration.ofHours(1))));
        refresh.withReferences(references).run(other);
        assertThat(w.watches.find(other).orElseThrow().referenceText()).endsWith(CHANGED.substring(5));
    }

    @Test
    void repriseDuTexteDuTicket() {
        w.tracker.issues.put("PAY-4", new JiraIssue("PAY-4", "Paiement en ligne", CHANGED,
                JiraWorld.JIRA_T0.plus(Duration.ofHours(1))));
        RefreshImportedText.Refreshed r = refresh.run(story);
        assertThat(r.session().need().text()).isEqualTo(CHANGED.substring(5));
        assertThat(r.ticket().importedText()).isEqualTo(CHANGED.substring(5));
        assertThat(r.ticket().lastKnownUpdated()).isEqualTo(JiraWorld.JIRA_T0.plus(Duration.ofHours(1)));
        assertThat(r.ticket().lastKnownDescriptionHash()).isEqualTo(ConflictDetector.hash(CHANGED));
        assertThat(w.sessions.find(story).orElseThrow().need().text()).isEqualTo(CHANGED.substring(5));
        assertThat(w.tickets.findBySession(story).orElseThrow().importedText()).isEqualTo(CHANGED.substring(5));
        assertThat(w.llm.calls()).isZero();
        assertThat(w.tracker.writes).isEmpty();
    }

    @Test
    void refuseeDesQuUneVersionExiste() {
        w.versions.save(new SpecificationVersion(UUID.randomUUID(), story, 1, fr.kawamind.domain.specification.Specs.valid(), "h",
                fr.kawamind.domain.specification.VersionOrigin.GENERATED, "# Paiement", w.clock.now()));
        assertThatThrownBy(() -> refresh.run(story)).isInstanceOfSatisfying(DomainException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.VALIDATION_FAILED));
    }

    @Test
    void sessionSansTicketOuInconnue() {
        assertThatThrownBy(() -> refresh.run(UUID.randomUUID())).isInstanceOfSatisfying(DomainException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
    }

    /** 032, FR-004 : le texte d'une story implémentée ne change plus. */
    @Test
    void rafraichirLeTexteRefuseUneStoryImplementee() {
        new ChangeStatus(w.sessions, w.clock).run(story, ImplementationStatus.IMPLEMENTED, false);
        w.tracker.issues.put("PAY-4", new JiraIssue("PAY-4", "Paiement en ligne", CHANGED,
                JiraWorld.JIRA_T0.plus(Duration.ofHours(1))));
        int reads = w.tracker.calls.size();
        assertThatThrownBy(() -> refresh.run(story)).isInstanceOfSatisfying(DomainException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.SPECIFICATION_LOCKED));
        assertThat(w.tracker.calls).hasSize(reads);
        assertThat(w.sessions.find(story).orElseThrow().need().text()).isEqualTo(DESCRIPTION.substring(5));
        assertThat(w.tickets.findBySession(story).orElseThrow().importedText()).isEqualTo(DESCRIPTION.substring(5));
    }
}
