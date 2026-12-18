package fr.kawamind.application.jira;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.kawamind.application.knowledge.SessionKnowledge;
import fr.kawamind.domain.consent.ConsentService;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.jira.ConflictDetector;
import fr.kawamind.domain.jira.IssueTrackerException.Kind;
import fr.kawamind.domain.jira.JiraIssue;
import fr.kawamind.domain.jira.JiraLabel;
import fr.kawamind.domain.jira.LinkedJiraTicket.SyncState;
import fr.kawamind.domain.project.Project;
import fr.kawamind.domain.session.SessionOrigin;
import fr.kawamind.domain.session.SessionState;
import fr.kawamind.support.JiraWorld;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** T007 (026, US1) : ticket repris tel quel, sans version ni appel au modèle. */
class ImportJiraIssueAsIsTest {

    static final String DESCRIPTION = "wiki:Les clients doivent pouvoir payer leur panier en ligne par carte bancaire.";

    // Jira seulement : l'import tel quel ne demande pas le consentement Copilot
    final JiraWorld w = new JiraWorld().configureJira().grant(ConsentService.JIRA);
    final fr.kawamind.support.InMemoryTechnicalIssueTypes technicalTypes =
            new fr.kawamind.support.InMemoryTechnicalIssueTypes();
    ImportJiraIssue importer;

    @BeforeEach
    void setUp() {
        importer = new ImportJiraIssue(w.tracker, w.jira, w.markup, w.llm, w.policy, w.sessions, w.projects, w.versions,
                w.tickets, w.clock, w.ids, SessionKnowledge.sheetOnly(w.projects),
                new JiraLabelling(w.jiraLabels, w.ticketLabels, w.tracker), technicalTypes);
        w.tracker.issues.put("PAY-4", new JiraIssue("PAY-4", "Paiement en ligne", DESCRIPTION, JiraWorld.JIRA_T0));
    }

    /** 033 (FR-012) : la story importée prend le statut de son ticket. */
    @Test
    void laStoryImporteeRelitLeStatutDeSonTicket() {
        java.util.List<java.util.UUID> linked = new java.util.ArrayList<>();
        importer.withLinked(linked::add);
        ImportJiraIssue.Imported r = importer.asIs("PAY-4");
        assertThat(linked).containsExactly(r.session().id());
        importer.asIs("PAY-4");
        assertThat(linked).hasSize(1);
    }

    @Test
    void storyLieeSansVersionNiModele() {
        ImportJiraIssue.Imported r = importer.asIs("PAY-4");

        assertThat(r.existing()).isFalse();
        assertThat(r.version()).isNull();
        assertThat(r.session().origin()).isEqualTo(SessionOrigin.JIRA_IMPORT);
        assertThat(r.session().state()).isEqualTo(SessionState.READY_TO_GENERATE);
        assertThat(r.session().name()).isEqualTo("Paiement en ligne");
        assertThat(r.session().need().text()).isEqualTo(DESCRIPTION.substring(5));
        assertThat(r.ticket().linkedVersionNumber()).isZero();
        assertThat(r.ticket().syncState()).isEqualTo(SyncState.IN_SYNC);
        assertThat(r.ticket().importedText()).isEqualTo(DESCRIPTION.substring(5));
        assertThat(r.ticket().lastKnownUpdated()).isEqualTo(JiraWorld.JIRA_T0);
        assertThat(r.ticket().lastKnownDescriptionHash()).isEqualTo(ConflictDetector.hash(DESCRIPTION));
        assertThat(w.versions.list(r.session().id())).isEmpty();
        assertThat(w.llm.structureRequests).isEmpty();
        assertThat(w.tracker.writes).isEmpty();
    }

    @Test
    void texteEntierGardeEtBesoinBorne() {
        String longText = "mot ".repeat(3000);
        w.tracker.issues.put("PAY-5", new JiraIssue("PAY-5", "Long", "wiki:" + longText, JiraWorld.JIRA_T0));
        ImportJiraIssue.Imported r = importer.asIs("PAY-5");
        assertThat(r.ticket().importedText()).isEqualTo(longText.strip());
        assertThat(r.session().need().text()).hasSizeLessThanOrEqualTo(10_000);
        // la troncature est annoncée à la rédaction, pas à l'import
        assertThat(r.truncated()).isTrue();
    }

    @Test
    void descriptionCourteCompleteeParLeTitreSinonRefus() {
        w.tracker.issues.put("PAY-6", new JiraIssue("PAY-6", "Les clients paient leur panier en ligne sur le site",
                "wiki:Par carte.", JiraWorld.JIRA_T0));
        assertThat(importer.asIs("PAY-6").session().need().text())
                .isEqualTo("Les clients paient leur panier en ligne sur le site\n\nPar carte.");
        w.tracker.issues.put("PAY-7", new JiraIssue("PAY-7", "Payer", "wiki:Vite.", JiraWorld.JIRA_T0));
        assertThatThrownBy(() -> importer.asIs("PAY-7")).isInstanceOfSatisfying(DomainException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.IMPORT_UNSTRUCTURABLE));
        assertThat(w.tickets.findByIssueKey("PAY-7")).isEmpty();
    }

    /** 034 (R5) : un agent importe un ticket dans le projet du ticket, pas dans le projet courant. */
    @Test
    void importDansLeProjetDonne() {
        java.util.UUID other = java.util.UUID.randomUUID();
        w.projects.save(fr.kawamind.domain.project.Project.create(other,
                fr.kawamind.domain.project.ProjectName.of("Paiements"), null, null, w.clock.now()));
        ImportJiraIssue.Imported r = importer.asIs("PAY-4", other);
        assertThat(r.session().projectId()).isEqualTo(other);
        assertThat(importer.asIs("PAY-4", other).session().id()).isEqualTo(r.session().id());
        assertThatThrownBy(() -> importer.asIs("PAY-5", java.util.UUID.randomUUID()))
                .isInstanceOfSatisfying(DomainException.class,
                        e -> assertThat(e.code()).isEqualTo(fr.kawamind.domain.error.ErrorCode.PROJECT_NOT_FOUND));
    }

    @Test
    void ticketDejaLieSansVersionRenvoieSaStory() {
        ImportJiraIssue.Imported first = importer.asIs("PAY-4");
        ImportJiraIssue.Imported again = importer.asIs("PAY-4");
        assertThat(again.existing()).isTrue();
        assertThat(again.session().id()).isEqualTo(first.session().id());
        assertThat(again.version()).isNull();
        assertThat(w.sessions.list()).hasSize(1);
        // le chemin avec rédaction ne réimporte pas non plus une story déjà liée
        assertThat(importer.run("PAY-4").session().id()).isEqualTo(first.session().id());
    }

    @Test
    void labelDeReconnaissancePoseOuSignale() {
        w.jiraLabels.save(Project.DEFAULT_ID, JiraLabel.of("spec-writer"), w.clock.now());
        ImportJiraIssue.Imported r = importer.asIs("PAY-4");
        assertThat(w.tracker.calls).contains("label PAY-4 spec-writer");
        assertThat(r.labelWarning()).isNull();

        w.tracker.issues.put("PAY-8", new JiraIssue("PAY-8", "Remboursement", DESCRIPTION, JiraWorld.JIRA_T0));
        w.tracker.labelFailure = Kind.REJECTED;
        ImportJiraIssue.Imported refused = importer.asIs("PAY-8");
        assertThat(refused.ticket().issueKey()).isEqualTo("PAY-8");
        assertThat(refused.labelWarning()).startsWith("Le label spec-writer n'a pas pu être posé sur PAY-8");
    }

    @Test
    void jiraInjoignableRienNEstCree() {
        w.tracker.failure = Kind.UNREACHABLE;
        assertThatThrownBy(() -> importer.asIs("PAY-4")).isInstanceOfSatisfying(DomainException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.JIRA_UNREACHABLE));
        assertThat(w.sessions.list()).isEmpty();
        assertThat(w.tickets.all()).isEmpty();
    }

    @Test
    void sansConsentementJiraRefus() {
        JiraWorld noJira = new JiraWorld().configureJira();
        ImportJiraIssue i = new ImportJiraIssue(noJira.tracker, noJira.jira, noJira.markup, noJira.llm, noJira.policy,
                noJira.sessions, noJira.projects, noJira.versions, noJira.tickets, noJira.clock, noJira.ids);
        assertThatThrownBy(() -> i.asIs("PAY-4")).isInstanceOfSatisfying(DomainException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.CONSENT_REQUIRED));
    }

    /** 030 (R10) : le type du ticket propose la nature ; sans réglage, la story est fonctionnelle. */
    @Test
    void laNatureEstProposeeDApresLeTypeDuTicket() {
        w.tracker.issues.put("PAY-20", new JiraIssue("PAY-20", "Migrer la CD", DESCRIPTION, JiraWorld.JIRA_T0,
                "Tâche technique"));
        w.tracker.issues.put("PAY-21", new JiraIssue("PAY-21", "Payer en trois fois", DESCRIPTION, JiraWorld.JIRA_T0,
                "Story"));
        assertThat(importer.asIs("PAY-20").session().nature())
                .isEqualTo(fr.kawamind.domain.session.StoryNature.FUNCTIONAL);

        technicalTypes.save(fr.kawamind.application.project.CurrentProject.resolve(w.projects).id(),
                fr.kawamind.domain.project.TechnicalIssueTypes.of(java.util.List.of("tâche TECHNIQUE")), JiraWorld.JIRA_T0);
        w.tracker.issues.put("PAY-22", new JiraIssue("PAY-22", "Migrer la CI", DESCRIPTION, JiraWorld.JIRA_T0,
                "Tâche technique"));
        ImportJiraIssue.Imported technical = importer.asIs("PAY-22");
        assertThat(technical.session().nature()).isEqualTo(fr.kawamind.domain.session.StoryNature.TECHNICAL);
        assertThat(technical.ticket().issueType()).isEqualTo("Tâche technique");
        assertThat(w.sessions.find(technical.session().id()).orElseThrow().nature())
                .isEqualTo(fr.kawamind.domain.session.StoryNature.TECHNICAL);
        assertThat(importer.asIs("PAY-21").session().nature())
                .isEqualTo(fr.kawamind.domain.session.StoryNature.FUNCTIONAL);
    }
}
