package fr.kawamind.application.session;

import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.jira.LinkedJiraTicket;
import fr.kawamind.domain.knowledge.KnowledgeKind;
import fr.kawamind.domain.port.ClockPort;
import fr.kawamind.domain.port.KnowledgeIndex;
import fr.kawamind.domain.port.LinkedTicketRepository;
import fr.kawamind.domain.port.SessionRepository;
import fr.kawamind.domain.port.StatusMappingRepository;
import fr.kawamind.domain.port.StoryTracker;
import fr.kawamind.domain.port.TrackerStatusRepository;
import fr.kawamind.domain.session.Implementation;
import fr.kawamind.domain.session.ImplementationStatus;
import fr.kawamind.domain.session.SessionListing;
import fr.kawamind.domain.session.StatusMapping;
import fr.kawamind.domain.session.TrackerStatus;
import java.util.Optional;
import java.util.UUID;
import org.jboss.logging.Logger;

/**
 * Le statut d'une story liée reflète celui de son ticket (033, FR-001, research R1, R5) : lu dans
 * l'index après chaque synchronisation Jira, relu dans Jira à l'ouverture de la story et par les
 * agents, traduit par la correspondance du projet, enregistré avec l'acteur {@code TRACKER}.
 */
public class ReconcileStoryStatuses {

    private static final Logger LOG = Logger.getLogger(ReconcileStoryStatuses.class);

    /** Statut de la story, statut du ticket (vide si elle n'est pas liée) ; {@code stale} : la relecture a échoué. */
    public record Refreshed(Implementation implementation, Optional<TrackerStatus> tracker, boolean stale) {
    }

    private final SessionRepository sessions;
    private final LinkedTicketRepository tickets;
    private final KnowledgeIndex index;
    private final StatusMappingRepository mappings;
    private final TrackerStatusRepository trackers;
    private final StoryTracker tracker;
    private final ClockPort clock;
    /** Suivi des tâches (023) : son statut d'arrivée vaut implémentée sans autre réglage ; null : ignoré. */
    private fr.kawamind.domain.port.TaskWorkflowRepository workflows;

    public ReconcileStoryStatuses(SessionRepository sessions, LinkedTicketRepository tickets, KnowledgeIndex index,
            StatusMappingRepository mappings, TrackerStatusRepository trackers, StoryTracker tracker, ClockPort clock) {
        this.sessions = sessions;
        this.tickets = tickets;
        this.index = index;
        this.mappings = mappings;
        this.trackers = trackers;
        this.tracker = tracker;
        this.clock = clock;
    }

    /** 033 : le statut d'arrivée des tâches (023) compte dans la correspondance effective. */
    public ReconcileStoryStatuses withWorkflows(fr.kawamind.domain.port.TaskWorkflowRepository taskWorkflows) {
        this.workflows = taskWorkflows;
        return this;
    }

    /** Correspondance effective du projet : son réglage, et le statut d'arrivée des tâches à défaut. */
    public StatusMapping mapping(UUID projectId) {
        StatusMapping mapping = mappings.find(projectId).orElse(StatusMapping.NONE);
        if (workflows == null) {
            return mapping;
        }
        return workflows.find(projectId).filter(fr.kawamind.domain.task.TaskWorkflow::configured)
                .map(w -> mapping.withArrival(w.arrivalStatus())).orElse(mapping);
    }

    /** Après la synchronisation Jira d'un projet : chaque story liée prend le statut indexé de son ticket. */
    public void fromIndex(UUID projectId) {
        for (SessionListing s : sessions.list()) {
            if (!s.readable() || !projectId.equals(s.projectId())) {
                continue;
            }
            tickets.findBySession(s.id()).ifPresent(link -> index
                    .find(projectId, new KnowledgeIndex.Key(KnowledgeKind.TICKET, link.issueKey(), 0))
                    .filter(item -> item.status() != null && !item.status().isBlank())
                    .ifPresent(item -> apply(s.id(), new TrackerStatus(link.issueKey(), item.status(),
                            item.statusCategory(), clock.now()))));
        }
    }

    /** Relecture directe du ticket d'une story ; Jira injoignable garde le dernier statut connu. */
    public Refreshed refresh(UUID sessionId) {
        Implementation current = sessions.implementation(sessionId).orElseThrow(
                () -> new DomainException(ErrorCode.NOT_FOUND));
        Optional<LinkedJiraTicket> link = tickets.findBySession(sessionId);
        if (link.isEmpty()) {
            return new Refreshed(current, Optional.empty(), false);
        }
        UUID projectId = sessions.find(sessionId).map(s -> s.projectId()).orElseThrow();
        try {
            TrackerStatus read = tracker.read(projectId, link.get().issueKey());
            return new Refreshed(apply(sessionId, read), Optional.of(read), false);
        } catch (DomainException e) {
            LOG.debugf("Statut de %s non relu : %s", link.get().issueKey(), e.userMessage());
            return new Refreshed(current, trackers.find(sessionId), true);
        }
    }

    /** Statut lu du ticket : gardé, traduit, et enregistré s'il change le statut de la story. */
    public Implementation apply(UUID sessionId, TrackerStatus status) {
        UUID projectId = sessions.find(sessionId).map(s -> s.projectId()).orElseThrow(
                () -> new DomainException(ErrorCode.NOT_FOUND));
        trackers.save(sessionId, status);
        StatusMapping mapping = mapping(projectId);
        Implementation current = sessions.implementation(sessionId).orElseThrow();
        Implementation next = current.change(status.translated(mapping), ImplementationStatus.Actor.TRACKER, false,
                clock.now());
        if (!next.equals(current)) {
            sessions.saveImplementation(sessionId, next);
        }
        return next;
    }
}
