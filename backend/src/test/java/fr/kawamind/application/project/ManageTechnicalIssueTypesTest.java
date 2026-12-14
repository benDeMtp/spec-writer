package fr.kawamind.application.project;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.kawamind.domain.consent.ConsentService;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.jira.IssueTrackerException;
import fr.kawamind.support.InMemoryTechnicalIssueTypes;
import fr.kawamind.support.JiraWorld;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** 030 (R10) : rubrique « Stories techniques » des réglages du projet. */
class ManageTechnicalIssueTypesTest {

    final JiraWorld w = new JiraWorld().configureJira().grant(ConsentService.JIRA);
    final InMemoryTechnicalIssueTypes repo = new InMemoryTechnicalIssueTypes();
    final ManageTechnicalIssueTypes manage = new ManageTechnicalIssueTypes(w.projects, repo, w.jira, w.tracker, w.clock);

    UUID project() {
        return CurrentProject.resolve(w.projects).id();
    }

    @Test
    void videParDefautEtTypesDeLInstanceProposes() {
        ManageTechnicalIssueTypes.View view = manage.view(project());
        assertThat(view.issueTypes()).isEmpty();
        assertThat(view.available()).containsExactly("Bug", "Story");
    }

    @Test
    void enregistreSansDoublonEtRelu() {
        ManageTechnicalIssueTypes.View saved = manage.save(project(), List.of("Spike", "spike", "Tâche technique"));
        assertThat(saved.issueTypes()).containsExactly("Spike", "Tâche technique");
        assertThat(manage.view(project()).issueTypes()).containsExactly("Spike", "Tâche technique");
        assertThat(manage.of(project()).proposes("SPIKE")).isTrue();
        assertThatThrownBy(() -> manage.save(project(), List.of(""))).isInstanceOfSatisfying(DomainException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.VALIDATION_FAILED));
    }

    @Test
    void jiraInjoignableOuSansAccordLaListeEstVide() {
        w.tracker.failure = IssueTrackerException.Kind.UNREACHABLE;
        assertThat(manage.view(project()).available()).isEmpty();
        JiraWorld noConsent = new JiraWorld().configureJira();
        ManageTechnicalIssueTypes other = new ManageTechnicalIssueTypes(noConsent.projects, repo, noConsent.jira,
                noConsent.tracker, noConsent.clock);
        assertThat(other.view(CurrentProject.resolve(noConsent.projects).id()).available()).isEmpty();
    }

    @Test
    void projetInconnu() {
        assertThatThrownBy(() -> manage.view(UUID.randomUUID())).isInstanceOfSatisfying(DomainException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.PROJECT_NOT_FOUND));
    }
}
