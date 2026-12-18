package fr.kawamind.application.session;

import static org.assertj.core.api.Assertions.assertThat;

import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.jira.LinkedJiraTicket;
import fr.kawamind.domain.knowledge.KnowledgeItem;
import fr.kawamind.domain.port.StoryTracker;
import fr.kawamind.domain.project.Project;
import fr.kawamind.domain.question.Questionnaire;
import fr.kawamind.domain.session.Implementation;
import fr.kawamind.domain.session.ImplementationStatus;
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
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** T010 (033, research R1, R5) : le statut d'une story liée reflète celui de son ticket. */
class ReconcileStoryStatusesTest {

    static final UUID PROJECT = Project.DEFAULT_ID;
    static final Instant T0 = Instant.parse("2026-12-18T09:00:00Z");

    final InMemorySessions sessions = new InMemorySessions();
    final InMemoryLinkedTickets tickets = new InMemoryLinkedTickets();
    final InMemoryKnowledgeIndex index = new InMemoryKnowledgeIndex();
    final InMemoryStatusMappings mappings = new InMemoryStatusMappings();
    final InMemoryTrackerStatuses trackers = new InMemoryTrackerStatuses();
    final FixedClock clock = new FixedClock(T0);
    final FakeStoryTracker live = new FakeStoryTracker();
    ReconcileStoryStatuses reconcile;

    @BeforeEach
    void setUp() {
        reconcile = new ReconcileStoryStatuses(sessions, tickets, index, mappings, trackers, live, clock);
    }

    Session story(String key) {
        Session s = Session.start(UUID.randomUUID(), PROJECT,
                Need.of("Le commercial relance les devis expirés depuis plus de trente jours."), null, T0);
        sessions.save(s, Questionnaire.empty());
        if (key != null) {
            tickets.save(LinkedJiraTicket.asIs(s.id(), key, "https://jira/browse/" + key, "Story", T0, null, "texte", T0));
        }
        return s;
    }

    void indexed(String key, String status, String category) {
        index.save(KnowledgeItem.ticket(PROJECT, key, "T", "", status, category, "Story", T0, T0), null, null);
    }

    @Test
    void laSynchronisationTraduitLeStatutDuTicketIndexe() {
        Session linked = story("AGD-1");
        Session local = story(null);
        indexed("AGD-1", "En revue", "indeterminate");

        reconcile.fromIndex(PROJECT);

        assertThat(sessions.implementation(linked.id()).orElseThrow().status()).isEqualTo(ImplementationStatus.IN_PROGRESS);
        assertThat(trackers.find(linked.id())).contains(new TrackerStatus("AGD-1", "En revue", "indeterminate", T0));
        assertThat(sessions.implementation(local.id()).orElseThrow().status()).isEqualTo(ImplementationStatus.DRAFT);
    }

    @Test
    void laCorrespondanceDuProjetEstAppliquee() {
        Session linked = story("AGD-1");
        mappings.save(PROJECT, StatusMapping.of(List.of(), List.of(), List.of("En recette")), T0);
        indexed("AGD-1", "En recette", "indeterminate");
        reconcile.fromIndex(PROJECT);
        Implementation impl = sessions.implementation(linked.id()).orElseThrow();
        assertThat(impl.status()).isEqualTo(ImplementationStatus.IMPLEMENTED);
        assertThat(impl.implementedAt()).isEqualTo(T0);
    }

    @Test
    void leStatutDArriveeDesTachesVautImplementee() {
        fr.kawamind.support.InMemoryTaskWorkflows workflows = new fr.kawamind.support.InMemoryTaskWorkflows();
        workflows.save(PROJECT, fr.kawamind.domain.task.TaskWorkflow.of("Réalisée", List.of()), T0);
        reconcile.withWorkflows(workflows);
        Session linked = story("AGD-1");
        indexed("AGD-1", "Réalisée", "indeterminate");
        reconcile.fromIndex(PROJECT);
        assertThat(sessions.implementation(linked.id()).orElseThrow().status()).isEqualTo(ImplementationStatus.IMPLEMENTED);
        assertThat(reconcile.mapping(PROJECT).target(ImplementationStatus.IMPLEMENTED)).contains("Réalisée");
    }

    @Test
    void unTicketAbsentDeLIndexNeChangeRien() {
        Session linked = story("AGD-9");
        reconcile.fromIndex(PROJECT);
        assertThat(sessions.implementation(linked.id()).orElseThrow().status()).isEqualTo(ImplementationStatus.DRAFT);
        assertThat(trackers.find(linked.id())).isEmpty();
    }

    @Test
    void ticketRouvertLaStoryQuitteImplementeeSansConfirmation() {
        Session linked = story("AGD-1");
        sessions.saveImplementation(linked.id(), new Implementation(ImplementationStatus.IMPLEMENTED, T0, null));
        indexed("AGD-1", "À faire", "new");
        reconcile.fromIndex(PROJECT);
        assertThat(sessions.implementation(linked.id()).orElseThrow().status()).isEqualTo(ImplementationStatus.READY);
    }

    @Test
    void relectureDirecteALOuverture() {
        Session linked = story("AGD-1");
        live.status = new TrackerStatus("AGD-1", "Terminé", "done", T0);
        ReconcileStoryStatuses.Refreshed r = reconcile.refresh(linked.id());
        assertThat(r.implementation().status()).isEqualTo(ImplementationStatus.IMPLEMENTED);
        assertThat(r.tracker()).contains(live.status);
        assertThat(r.stale()).isFalse();
    }

    @Test
    void jiraInjoignableLeDernierStatutConnuEstGarde() {
        Session linked = story("AGD-1");
        TrackerStatus known = new TrackerStatus("AGD-1", "En cours", "indeterminate", T0.minusSeconds(3600));
        reconcile.apply(linked.id(), known);
        live.failure = new DomainException(ErrorCode.JIRA_UNREACHABLE);
        ReconcileStoryStatuses.Refreshed r = reconcile.refresh(linked.id());
        assertThat(r.stale()).isTrue();
        assertThat(r.tracker()).contains(known);
        assertThat(r.implementation().status()).isEqualTo(ImplementationStatus.IN_PROGRESS);
    }

    @Test
    void storyNonLieeRienALire() {
        Session local = story(null);
        ReconcileStoryStatuses.Refreshed r = reconcile.refresh(local.id());
        assertThat(r.tracker()).isEmpty();
        assertThat(r.stale()).isFalse();
        assertThat(live.reads).isZero();
    }

    /** Gestionnaire de tickets simulé : un statut lu, ou une panne. */
    static final class FakeStoryTracker implements StoryTracker {
        TrackerStatus status;
        DomainException failure;
        int reads;

        @Override
        public TrackerStatus read(UUID projectId, String issueKey) {
            reads++;
            if (failure != null) {
                throw failure;
            }
            return status;
        }

        @Override
        public TrackerStatus move(UUID projectId, String issueKey, ImplementationStatus target, StatusMapping mapping) {
            throw new UnsupportedOperationException();
        }
    }
}
