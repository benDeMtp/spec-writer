package fr.kawamind.application.jira;

import static fr.kawamind.domain.session.ImplementationStatus.IMPLEMENTED;
import static fr.kawamind.domain.session.ImplementationStatus.IN_PROGRESS;
import static fr.kawamind.domain.session.ImplementationStatus.READY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.kawamind.application.task.TaskJira;
import fr.kawamind.domain.consent.ConsentService;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.jira.IssueTrackerException.Kind;
import fr.kawamind.domain.jira.TrackedIssue;
import fr.kawamind.domain.jira.Transition;
import fr.kawamind.domain.project.Project;
import fr.kawamind.domain.session.StatusMapping;
import fr.kawamind.domain.session.TrackerStatus;
import fr.kawamind.domain.task.TaskWorkflow;
import fr.kawamind.support.InMemoryTaskWorkflows;
import fr.kawamind.support.JiraWorld;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** T009, T020 (033, research R3) : statut d'un ticket de story lu et changé dans Jira. */
class JiraStoryTrackerTest {

    static final UUID PROJECT = Project.DEFAULT_ID;
    static final String KEY = "PROJ-7";

    JiraWorld w;
    InMemoryTaskWorkflows workflows;
    JiraStoryTracker stories;

    @BeforeEach
    void setUp() {
        w = new JiraWorld().grant(ConsentService.JIRA).configureJira();
        workflows = new InMemoryTaskWorkflows();
        stories = new JiraStoryTracker(w.jira, w.tracker, new TaskJira(w.tracker), workflows, w.clock);
        ticket("À faire", "new");
    }

    void ticket(String status, String category) {
        w.tracker.tracked.put(KEY, new TrackedIssue(KEY, "Relances", "", status, category, "Story",
                Instant.parse("2026-12-01T09:00:00Z")));
    }

    @Test
    void litLeStatutDuTicket() {
        ticket("En revue", "indeterminate");
        TrackerStatus read = stories.read(PROJECT, KEY);
        assertThat(read).isEqualTo(new TrackerStatus(KEY, "En revue", "indeterminate", w.clock.now()));
    }

    @Test
    void ticketSansStatutRefuse() {
        ticket(null, null);
        assertThatThrownBy(() -> stories.read(PROJECT, KEY)).isInstanceOfSatisfying(DomainException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.JIRA_REJECTED));
    }

    @Test
    void jiraInjoignableALaLecture() {
        w.tracker.failure = Kind.UNREACHABLE;
        assertThatThrownBy(() -> stories.read(PROJECT, KEY)).isInstanceOfSatisfying(DomainException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.JIRA_UNREACHABLE));
    }

    @Test
    void sansReglageLaCategorieDecideDeLaTransition() {
        TrackerStatus after = stories.move(PROJECT, KEY, IN_PROGRESS, StatusMapping.NONE);
        assertThat(w.tracker.writes).containsExactly("transition " + KEY + " indeterminate");
        assertThat(after.category()).isEqualTo("indeterminate");
    }

    @Test
    void dejaAuStatutViseRienNEstEnvoye() {
        ticket("En revue", "indeterminate");
        stories.move(PROJECT, KEY, IN_PROGRESS, StatusMapping.NONE);
        assertThat(w.tracker.writes).isEmpty();
    }

    @Test
    void lePremierStatutDuReglageEstVise() {
        ticket("En cours", "indeterminate");
        w.tracker.workflows.put(KEY, List.of(new Transition("31", "Terminer", "done", "Terminé"),
                new Transition("41", "Recetter", "indeterminate", "En recette")));
        StatusMapping mapping = StatusMapping.of(List.of(), List.of(), List.of("En recette", "Terminé"));
        TrackerStatus after = stories.move(PROJECT, KEY, IMPLEMENTED, mapping);
        assertThat(after.name()).isEqualTo("En recette");
    }

    @Test
    void implementeeSansReglageVaAuStatutDArriveeDesTachesSIlExiste() {
        ticket("En cours", "indeterminate");
        workflows.save(PROJECT, TaskWorkflow.of("Réalisée", List.of()), w.clock.now());
        w.tracker.workflows.put(KEY, List.of(new Transition("31", "Terminer", "done", "Terminé"),
                new Transition("51", "Réaliser", "done", "Réalisée")));
        assertThat(stories.move(PROJECT, KEY, IMPLEMENTED, StatusMapping.NONE).name()).isEqualTo("Réalisée");
    }

    @Test
    void terminerPrefereLaTransitionDeFinEtJamaisUneAnnulation() {
        ticket("En cours", "indeterminate");
        w.tracker.workflows.put(KEY, List.of(new Transition("41", "Annuler", "done", "Annulé"),
                new Transition("71", "Archiver", "done", "Archivé"), new Transition("31", "Livrer", "done", "Resolved")));
        assertThat(stories.move(PROJECT, KEY, IMPLEMENTED, StatusMapping.NONE).name()).isEqualTo("Resolved");
    }

    @Test
    void unSeulDetourParEnCoursDepuisAFaire() {
        w.tracker.workflowsByStatus.put(KEY + "|À faire",
                List.of(new Transition("21", "Commencer", "indeterminate", "En cours")));
        w.tracker.workflowsByStatus.put(KEY + "|En cours", List.of(new Transition("31", "Terminer", "done", "Terminé")));
        TrackerStatus after = stories.move(PROJECT, KEY, IMPLEMENTED, StatusMapping.NONE);
        assertThat(w.tracker.writes).containsExactly("transition " + KEY + " indeterminate", "transition " + KEY + " done");
        assertThat(after.category()).isEqualTo("done");
    }

    @Test
    void aucuneTransitionPossibleRefusEtRienNeChange() {
        ticket("En cours", "indeterminate");
        w.tracker.workflows.put(KEY, List.of(new Transition("41", "Annuler", "done", "Annulé")));
        assertThatThrownBy(() -> stories.move(PROJECT, KEY, READY, StatusMapping.NONE))
                .isInstanceOfSatisfying(DomainException.class, e -> {
                    assertThat(e.code()).isEqualTo(ErrorCode.NO_TRANSITION);
                    assertThat(e.userMessage()).contains(KEY).contains("En cours").contains("Prête à implémenter");
                });
        assertThat(w.tracker.writes).isEmpty();
    }

    @Test
    void refusDeJiraEtJiraInjoignableDistingues() {
        w.tracker.transitionFailure = Kind.REJECTED;
        assertThatThrownBy(() -> stories.move(PROJECT, KEY, IN_PROGRESS, StatusMapping.NONE))
                .isInstanceOfSatisfying(DomainException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.JIRA_REFUSED));
        w.tracker.transitionFailure = Kind.UNREACHABLE;
        assertThatThrownBy(() -> stories.move(PROJECT, KEY, IN_PROGRESS, StatusMapping.NONE))
                .isInstanceOfSatisfying(DomainException.class,
                        e -> assertThat(e.code()).isEqualTo(ErrorCode.JIRA_UNREACHABLE));
    }

    @Test
    void affecteAuProprietaireDuJetonAvantDeCommencerSansBloquer() {
        w.tracker.assignFailure = Kind.FORBIDDEN;
        stories.move(PROJECT, KEY, IN_PROGRESS, StatusMapping.NONE);
        assertThat(w.tracker.calls).contains("assign " + KEY + " ada");
        assertThat(w.tracker.writes).containsExactly("transition " + KEY + " indeterminate");
    }

    @Test
    void revenirAPreteNAffectePas() {
        ticket("En cours", "indeterminate");
        stories.move(PROJECT, KEY, READY, StatusMapping.NONE);
        assertThat(w.tracker.calls).noneMatch(c -> c.startsWith("assign"));
        assertThat(w.tracker.writes).containsExactly("transition " + KEY + " new");
    }
}
