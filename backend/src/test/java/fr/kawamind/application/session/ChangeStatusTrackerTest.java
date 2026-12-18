package fr.kawamind.application.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.jira.LinkedJiraTicket;
import fr.kawamind.domain.project.Project;
import fr.kawamind.domain.question.Questionnaire;
import fr.kawamind.domain.session.Implementation;
import fr.kawamind.domain.session.ImplementationStatus;
import fr.kawamind.domain.session.Need;
import fr.kawamind.domain.session.Session;
import fr.kawamind.domain.session.TrackerStatus;
import fr.kawamind.domain.task.TaskTracking;
import fr.kawamind.support.FixedClock;
import fr.kawamind.support.InMemoryKnowledgeIndex;
import fr.kawamind.support.InMemoryLinkedTickets;
import fr.kawamind.support.InMemorySessions;
import fr.kawamind.support.InMemoryStatusMappings;
import fr.kawamind.support.InMemoryTasks;
import fr.kawamind.support.InMemoryTrackerStatuses;
import fr.kawamind.support.MovingStoryTracker;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** T024, T034 (033) : l'utilisateur change le statut d'une story ; liée, le changement passe par Jira. */
class ChangeStatusTrackerTest {

    static final UUID PROJECT = Project.DEFAULT_ID;
    static final Instant T0 = Instant.parse("2026-12-18T09:00:00Z");

    final InMemorySessions sessions = new InMemorySessions();
    final InMemoryLinkedTickets tickets = new InMemoryLinkedTickets();
    final InMemoryTrackerStatuses trackers = new InMemoryTrackerStatuses();
    final InMemoryTasks tasks = new InMemoryTasks();
    final FixedClock clock = new FixedClock(T0);
    final MovingStoryTracker jira = new MovingStoryTracker();
    boolean projectLinked = true;
    ChangeStatus change;

    @BeforeEach
    void setUp() {
        InMemoryStatusMappings mappings = new InMemoryStatusMappings();
        ReconcileStoryStatuses reconcile = new ReconcileStoryStatuses(sessions, tickets, new InMemoryKnowledgeIndex(),
                mappings, trackers, jira, clock);
        change = new ChangeStatus(sessions, clock, tasks)
                .withTracker(new StoryStatuses(sessions, tickets, mappings, jira, reconcile, clock), p -> projectLinked);
    }

    Session story(String key, ImplementationStatus status) {
        Session s = Session.start(UUID.randomUUID(), PROJECT,
                Need.of("Le commercial relance les devis expirés depuis plus de trente jours."), null, T0);
        sessions.save(s, Questionnaire.empty());
        sessions.saveImplementation(s.id(), new Implementation(status, null, null));
        if (key != null) {
            tickets.save(LinkedJiraTicket.asIs(s.id(), key, "https://jira/browse/" + key, "Story", T0, null, "texte", T0));
        }
        return s;
    }

    @Test
    void storyLieeLeChangementPasseParJira() {
        Session linked = story("AGD-1", ImplementationStatus.READY);
        jira.result = new TrackerStatus("AGD-1", "En cours", "indeterminate", T0);
        assertThat(change.run(linked.id(), ImplementationStatus.IN_PROGRESS, false).status())
                .isEqualTo(ImplementationStatus.IN_PROGRESS);
        assertThat(jira.moves).containsExactly("AGD-1 IN_PROGRESS");
    }

    @Test
    void storyLieeAvecTachesRetourAPreteSuspendLeSuivi() {
        Session linked = story("AGD-1", ImplementationStatus.IN_PROGRESS);
        tasks.replaceAll(linked.id(), java.util.List.of(fr.kawamind.domain.task.SpecTask.fromJira(UUID.randomUUID(),
                linked.id(), 0, "Écrire le batch de relance", "AGD-2", fr.kawamind.domain.task.TaskStatus.IN_PROGRESS,
                "En cours", T0)));
        jira.result = new TrackerStatus("AGD-1", "À faire", "new", T0);
        change.run(linked.id(), ImplementationStatus.READY, false);
        assertThat(tasks.tracking(linked.id())).isEqualTo(TaskTracking.SUSPENDED);
        assertThatThrownBy(() -> change.run(linked.id(), ImplementationStatus.IN_PROGRESS, false))
                .isInstanceOfSatisfying(DomainException.class,
                        e -> assertThat(e.code()).isEqualTo(ErrorCode.STATUS_FOLLOWS_TASKS));
    }

    @Test
    void storyNonLieeDUnProjetRelieResteEnBrouillon() {
        Session local = story(null, ImplementationStatus.DRAFT);
        assertThatThrownBy(() -> change.run(local.id(), ImplementationStatus.READY, false))
                .isInstanceOfSatisfying(DomainException.class,
                        e -> assertThat(e.code()).isEqualTo(ErrorCode.TICKET_REQUIRED));
        assertThat(change.run(local.id(), ImplementationStatus.DRAFT, false).status())
                .isEqualTo(ImplementationStatus.DRAFT);
        assertThat(jira.moves).isEmpty();
    }

    @Test
    void storyNonLieeDejaPretePeutRevenirEnBrouillon() {
        Session local = story(null, ImplementationStatus.READY);
        assertThat(change.run(local.id(), ImplementationStatus.DRAFT, false).status())
                .isEqualTo(ImplementationStatus.DRAFT);
    }

    @Test
    void projetSansJiraLesQuatreStatutsRestentLocaux() {
        projectLinked = false;
        Session local = story(null, ImplementationStatus.DRAFT);
        assertThat(change.run(local.id(), ImplementationStatus.IMPLEMENTED, false).status())
                .isEqualTo(ImplementationStatus.IMPLEMENTED);
        assertThat(jira.moves).isEmpty();
    }
}
