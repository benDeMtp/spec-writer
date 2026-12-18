package fr.kawamind.application.agent;

import fr.kawamind.application.jira.JiraScope;
import fr.kawamind.application.task.StoryFollow;
import fr.kawamind.application.task.StoryMove;
import fr.kawamind.domain.agent.AgentOperation;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.port.ClockPort;
import fr.kawamind.domain.port.SessionRepository;
import fr.kawamind.domain.port.TaskRepository;
import fr.kawamind.domain.task.TaskProgress;
import fr.kawamind.domain.session.Implementation;
import fr.kawamind.domain.session.ImplementationStatus;
import fr.kawamind.domain.session.Session;
import java.util.UUID;

/**
 * Outil MCP {@code set_feature_status} (FR-027) : READY → IN_PROGRESS et IN_PROGRESS → IMPLEMENTED
 * seulement. Chaque changement est consigné avec l'ancien et le nouveau statut ; l'utilisateur peut
 * rétablir le précédent.
 */
public class AgentChangeStatus {

    /** {@code story} : ce qui est arrivé à la story d'une feature sans tâches commencée ou implémentée (023) ; nul sinon. */
    public record Changed(UUID id, ImplementationStatus status, StoryMove story) {
    }

    private final SessionRepository sessions;
    private final ClockPort clock;
    private final AgentJournal journal;
    private final TaskRepository tasks;
    /** La story suit la feature (023, US4) ; sans lui (null), Jira n'est pas touché. */
    private final StoryFollow story;
    /** Périmètre des agents (024, US3). */
    private final JiraScope scope;
    /** Statut d'une feature liée changé dans Jira (033) ; sans lui (null), le statut reste local. */
    private fr.kawamind.application.session.StoryStatuses stories;

    public AgentChangeStatus(SessionRepository sessions, ClockPort clock, AgentJournal journal) {
        this(sessions, clock, journal, null);
    }

    /** {@code tasks} : une feature qui a des tâches suit leur avancement (015, R7). */
    public AgentChangeStatus(SessionRepository sessions, ClockPort clock, AgentJournal journal, TaskRepository tasks) {
        this(sessions, clock, journal, tasks, null);
    }

    public AgentChangeStatus(SessionRepository sessions, ClockPort clock, AgentJournal journal, TaskRepository tasks,
            StoryFollow story) {
        this(sessions, clock, journal, tasks, story, JiraScope.OPEN);
    }

    public AgentChangeStatus(SessionRepository sessions, ClockPort clock, AgentJournal journal, TaskRepository tasks,
            StoryFollow story, JiraScope scope) {
        this.scope = scope;
        this.story = story;
        this.tasks = tasks;
        this.sessions = sessions;
        this.clock = clock;
        this.journal = journal;
    }

    /** 033 : une feature liée change de statut par une transition de son ticket. */
    public AgentChangeStatus withStories(fr.kawamind.application.session.StoryStatuses storyStatuses) {
        this.stories = storyStatuses;
        return this;
    }

    public Changed run(String agentName, UUID featureId, ImplementationStatus target) {
        if (target == null) {
            throw new DomainException(ErrorCode.TRANSITION_NOT_ALLOWED);
        }
        Session session = sessions.find(featureId).orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND));
        scope.requireFeature(featureId);
        if (tasks != null && TaskProgress.total(tasks.tasks(featureId)) > 0) {
            throw new DomainException(ErrorCode.STATUS_FOLLOWS_TASKS, "Cette feature a des tâches : son statut suit leur "
                    + "avancement. Utilisez next_task, start_task et complete_task.");
        }
        Implementation current = sessions.implementation(featureId).orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND));
        java.util.Optional<Implementation> moved = stories == null ? java.util.Optional.empty()
                : stories.change(featureId, target, ImplementationStatus.Actor.AGENT, false);
        Implementation next = moved.orElseGet(() -> current.change(target, ImplementationStatus.Actor.AGENT, false,
                clock.now()));
        if (!next.equals(current)) {
            if (moved.isEmpty()) {
                sessions.saveImplementation(featureId, next);
            }
            journal.record(agentName, AgentOperation.SET_STATUS, session.projectId(), featureId, current.status(),
                    next.status());
        }
        // 033 : la transition du ticket est le changement lui-même
        StoryMove followed = moved.isPresent() ? null : follow(featureId, current.status(), next.status());
        return new Changed(featureId, next.status(), followed);
    }

    /**
     * La story suit une feature sans tâches (023, US4, FR-016) comme elle suit des tâches : en cours au
     * démarrage si elle était à faire, au statut d'arrivée une fois implémentée. Nul si rien ne bouge.
     */
    private StoryMove follow(UUID featureId, ImplementationStatus from, ImplementationStatus to) {
        if (story == null || from == to) {
            return null;
        }
        return switch (to) {
            case IN_PROGRESS -> story.started(featureId);
            case IMPLEMENTED -> story.allDone(featureId);
            default -> null;
        };
    }
}
