package fr.kawamind.application.session;

import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.jira.LinkedJiraTicket;
import fr.kawamind.domain.port.ClockPort;
import fr.kawamind.domain.port.LinkedTicketRepository;
import fr.kawamind.domain.port.SessionRepository;
import fr.kawamind.domain.port.StatusMappingRepository;
import fr.kawamind.domain.port.StoryTracker;
import fr.kawamind.domain.session.Implementation;
import fr.kawamind.domain.session.ImplementationStatus;
import fr.kawamind.domain.session.StatusMapping;
import fr.kawamind.domain.session.TrackerStatus;
import java.util.Optional;
import java.util.UUID;
import org.jboss.logging.Logger;

/**
 * Statut d'une story liée changé dans son gestionnaire de tickets (033, FR-004 à FR-006, research
 * R4) : les règles du statut sont vérifiées d'abord, la transition est faite dans Jira, puis le statut
 * relu est enregistré. Un refus de Jira ne change rien. Une story liée ne revient pas en brouillon.
 */
public class StoryStatuses {

    private static final Logger LOG = Logger.getLogger(StoryStatuses.class);

    private final SessionRepository sessions;
    private final LinkedTicketRepository tickets;
    private final StatusMappingRepository mappings;
    private final StoryTracker tracker;
    private final ReconcileStoryStatuses reconcile;
    private final ClockPort clock;

    public StoryStatuses(SessionRepository sessions, LinkedTicketRepository tickets, StatusMappingRepository mappings,
            StoryTracker tracker, ReconcileStoryStatuses reconcile, ClockPort clock) {
        this.clock = clock;
        this.sessions = sessions;
        this.tickets = tickets;
        this.mappings = mappings;
        this.tracker = tracker;
        this.reconcile = reconcile;
    }

    /** Vide si la story n'est pas liée : son statut reste local. */
    public Optional<Implementation> change(UUID sessionId, ImplementationStatus target, ImplementationStatus.Actor actor,
            boolean confirmUnlock) {
        Optional<LinkedJiraTicket> link = tickets.findBySession(sessionId);
        if (link.isEmpty()) {
            return Optional.empty();
        }
        if (target == ImplementationStatus.DRAFT) {
            throw new DomainException(ErrorCode.TRANSITION_NOT_ALLOWED,
                    "Une story liée à un ticket Jira ne revient pas en brouillon : son statut suit le ticket.");
        }
        Implementation current = sessions.implementation(sessionId)
                .orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND));
        // les règles d'abord : rien n'est envoyé à Jira pour un changement refusé ou sans effet
        if (current.change(target, actor, confirmUnlock, clock.now()).equals(current)) {
            return Optional.of(current);
        }
        UUID projectId = sessions.find(sessionId).orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND)).projectId();
        StatusMapping mapping = reconcile.mapping(projectId);
        String key = link.get().issueKey();
        TrackerStatus after = tracker.move(projectId, key, target, mapping);
        LOG.infof("Statut de %s changé par %s : %s demandé, « %s » dans Jira.", key, actor, target, after.name());
        return Optional.of(reconcile.apply(sessionId, after));
    }
}
