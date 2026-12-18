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
import fr.kawamind.domain.session.ImplementationStatus.Actor;
import fr.kawamind.domain.session.Need;
import fr.kawamind.domain.session.Session;
import fr.kawamind.domain.session.StatusMapping;
import fr.kawamind.domain.session.TrackerStatus;
import fr.kawamind.support.FixedClock;
import fr.kawamind.support.InMemoryKnowledgeIndex;
import fr.kawamind.support.InMemoryLinkedTickets;
import fr.kawamind.support.InMemorySessions;
import fr.kawamind.support.InMemoryStatusMappings;
import fr.kawamind.support.InMemoryTrackerStatuses;
import fr.kawamind.support.MovingStoryTracker;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** T022 (033, FR-004 à FR-006) : le statut d'une story liée se change dans Jira. */
class StoryStatusesTest {

    static final UUID PROJECT = Project.DEFAULT_ID;
    static final Instant T0 = Instant.parse("2026-12-18T09:00:00Z");

    final InMemorySessions sessions = new InMemorySessions();
    final InMemoryLinkedTickets tickets = new InMemoryLinkedTickets();
    final InMemoryStatusMappings mappings = new InMemoryStatusMappings();
    final InMemoryTrackerStatuses trackers = new InMemoryTrackerStatuses();
    final FixedClock clock = new FixedClock(T0);
    final MovingStoryTracker jira = new MovingStoryTracker();
    StoryStatuses stories;

    @BeforeEach
    void setUp() {
        ReconcileStoryStatuses reconcile = new ReconcileStoryStatuses(sessions, tickets, new InMemoryKnowledgeIndex(),
                mappings, trackers, jira, clock);
        stories = new StoryStatuses(sessions, tickets, mappings, jira, reconcile, clock);
    }

    Session story(String key, ImplementationStatus status) {
        Session s = Session.start(UUID.randomUUID(), PROJECT,
                Need.of("Le commercial relance les devis expirés depuis plus de trente jours."), null, T0);
        sessions.save(s, Questionnaire.empty());
        sessions.saveImplementation(s.id(), new Implementation(status,
                status == ImplementationStatus.IMPLEMENTED ? T0 : null, null));
        if (key != null) {
            tickets.save(LinkedJiraTicket.asIs(s.id(), key, "https://jira/browse/" + key, "Story", T0, null, "texte", T0));
        }
        return s;
    }

    @Test
    void storyNonLieeRienNEstFait() {
        Session local = story(null, ImplementationStatus.DRAFT);
        assertThat(stories.change(local.id(), ImplementationStatus.READY, Actor.USER, false)).isEmpty();
        assertThat(jira.moves).isEmpty();
    }

    @Test
    void laTransitionEstFaiteDansJiraPuisLeStatutReluEstEnregistre() {
        Session linked = story("AGD-1", ImplementationStatus.READY);
        jira.result = new TrackerStatus("AGD-1", "En revue", "indeterminate", T0);
        Implementation after = stories.change(linked.id(), ImplementationStatus.IN_PROGRESS, Actor.USER, false)
                .orElseThrow();
        assertThat(jira.moves).containsExactly("AGD-1 IN_PROGRESS");
        assertThat(after.status()).isEqualTo(ImplementationStatus.IN_PROGRESS);
        assertThat(sessions.implementation(linked.id()).orElseThrow().status())
                .isEqualTo(ImplementationStatus.IN_PROGRESS);
        assertThat(trackers.find(linked.id())).contains(jira.result);
    }

    @Test
    void uneStoryLieeNeRevientPasEnBrouillon() {
        Session linked = story("AGD-1", ImplementationStatus.READY);
        assertThatThrownBy(() -> stories.change(linked.id(), ImplementationStatus.DRAFT, Actor.USER, false))
                .isInstanceOfSatisfying(DomainException.class,
                        e -> assertThat(e.code()).isEqualTo(ErrorCode.TRANSITION_NOT_ALLOWED));
        assertThat(jira.moves).isEmpty();
    }

    @Test
    void lesReglesDuStatutSontVerifieesAvantJira() {
        Session done = story("AGD-1", ImplementationStatus.IMPLEMENTED);
        assertThatThrownBy(() -> stories.change(done.id(), ImplementationStatus.READY, Actor.USER, false))
                .isInstanceOfSatisfying(DomainException.class,
                        e -> assertThat(e.code()).isEqualTo(ErrorCode.UNLOCK_CONFIRMATION_REQUIRED));
        Session ready = story("AGD-2", ImplementationStatus.READY);
        assertThatThrownBy(() -> stories.change(ready.id(), ImplementationStatus.IMPLEMENTED, Actor.AGENT, false))
                .isInstanceOfSatisfying(DomainException.class,
                        e -> assertThat(e.code()).isEqualTo(ErrorCode.TRANSITION_NOT_ALLOWED));
        assertThat(jira.moves).isEmpty();
    }

    @Test
    void quitterImplementeeAvecConfirmation() {
        Session done = story("AGD-1", ImplementationStatus.IMPLEMENTED);
        jira.result = new TrackerStatus("AGD-1", "À faire", "new", T0);
        Implementation after = stories.change(done.id(), ImplementationStatus.READY, Actor.USER, true).orElseThrow();
        assertThat(after.status()).isEqualTo(ImplementationStatus.READY);
        assertThat(after.implementedAt()).isNull();
    }

    @Test
    void unRefusDeJiraNeChangeRien() {
        Session linked = story("AGD-1", ImplementationStatus.READY);
        jira.failure = new DomainException(ErrorCode.NO_TRANSITION);
        assertThatThrownBy(() -> stories.change(linked.id(), ImplementationStatus.IN_PROGRESS, Actor.USER, false))
                .isInstanceOfSatisfying(DomainException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NO_TRANSITION));
        assertThat(sessions.implementation(linked.id()).orElseThrow().status()).isEqualTo(ImplementationStatus.READY);
        assertThat(trackers.find(linked.id())).isEmpty();
    }

    @Test
    void laCorrespondanceDuProjetEstTransmise() {
        Session linked = story("AGD-1", ImplementationStatus.IN_PROGRESS);
        StatusMapping mapping = StatusMapping.of(List.of(), List.of(), List.of("En recette"));
        mappings.save(PROJECT, mapping, T0);
        jira.result = new TrackerStatus("AGD-1", "En recette", "indeterminate", T0);
        Implementation after = stories.change(linked.id(), ImplementationStatus.IMPLEMENTED, Actor.USER, false)
                .orElseThrow();
        assertThat(jira.mappings).containsExactly(mapping);
        assertThat(after.status()).isEqualTo(ImplementationStatus.IMPLEMENTED);
    }
}
