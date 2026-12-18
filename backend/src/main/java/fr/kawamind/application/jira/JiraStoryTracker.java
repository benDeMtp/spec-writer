package fr.kawamind.application.jira;

import fr.kawamind.application.task.TaskJira;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.jira.IssueStatus;
import fr.kawamind.domain.jira.IssueTrackerException;
import fr.kawamind.domain.jira.JiraEndpoint;
import fr.kawamind.domain.jira.Transition;
import fr.kawamind.domain.port.ClockPort;
import fr.kawamind.domain.port.IssueTracker;
import fr.kawamind.domain.port.StoryTracker;
import fr.kawamind.domain.port.TaskWorkflowRepository;
import fr.kawamind.domain.session.ImplementationStatus;
import fr.kawamind.domain.session.StatusMapping;
import fr.kawamind.domain.session.TrackerStatus;
import fr.kawamind.domain.task.StatusName;
import fr.kawamind.domain.task.TaskWorkflow;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Statut du ticket d'une story dans Jira (033, research R3). Une transition est retenue si son statut
 * d'arrivée se traduit par le statut visé : d'abord celle qui mène au statut nommé (premier du réglage,
 * ou statut d'arrivée des tâches de la 023 pour « implémentée »), puis, pour terminer, celle qui dit
 * « terminé », « résolu »…, enfin la première dans l'ordre de Jira. Jamais une annulation. Sans
 * transition directe, un ticket encore « à faire » passe une fois par « en cours ». Le ticket est
 * affecté au propriétaire du jeton avant d'avancer, sans que l'échec de l'affectation ne bloque.
 */
public class JiraStoryTracker implements StoryTracker {

    private final JiraAccess jira;
    private final IssueTracker tracker;
    private final TaskJira tasks;
    private final TaskWorkflowRepository workflows;
    private final ClockPort clock;

    public JiraStoryTracker(JiraAccess jira, IssueTracker tracker, TaskJira tasks, TaskWorkflowRepository workflows,
            ClockPort clock) {
        this.jira = jira;
        this.tracker = tracker;
        this.tasks = tasks;
        this.workflows = workflows;
        this.clock = clock;
    }

    @Override
    public TrackerStatus read(UUID projectId, String issueKey) {
        JiraEndpoint endpoint = jira.require().endpoint();
        try {
            return status(issueKey, tracker.issueStatus(endpoint, issueKey));
        } catch (IssueTrackerException e) {
            throw e.toDomain();
        }
    }

    @Override
    public TrackerStatus move(UUID projectId, String issueKey, ImplementationStatus target, StatusMapping mapping) {
        if (target == ImplementationStatus.DRAFT) {
            throw new DomainException(ErrorCode.TRANSITION_NOT_ALLOWED);
        }
        JiraEndpoint endpoint = jira.require().endpoint();
        Optional<String> named = mapping.target(target).or(() -> target == ImplementationStatus.IMPLEMENTED
                ? workflows.find(projectId).filter(TaskWorkflow::configured).map(TaskWorkflow::arrivalStatus)
                : Optional.empty());
        try {
            IssueStatus current = tracker.issueStatus(endpoint, issueKey);
            if (mapping.statusOf(current.status(), current.statusCategory()) == target) {
                return status(issueKey, current);
            }
            Optional<Transition> direct = choose(tracker.transitions(endpoint, issueKey), target, named, mapping);
            if (direct.isEmpty() && detourAllowed(current, target, mapping)) {
                Optional<Transition> start = choose(tracker.transitions(endpoint, issueKey),
                        ImplementationStatus.IN_PROGRESS, mapping.target(ImplementationStatus.IN_PROGRESS), mapping);
                if (start.isPresent()) {
                    send(endpoint, issueKey, current, start.get(), true);
                    current = tracker.issueStatus(endpoint, issueKey);
                    direct = choose(tracker.transitions(endpoint, issueKey), target, named, mapping);
                }
            }
            if (direct.isEmpty()) {
                throw new DomainException(ErrorCode.NO_TRANSITION, "Le workflow Jira de " + issueKey
                        + " n'offre aucune transition de « " + current.status() + " » vers « " + label(target)
                        + " »" + named.map(n -> " (" + n + ")").orElse("") + ". Faites-la dans Jira.");
            }
            send(endpoint, issueKey, current, direct.get(), target != ImplementationStatus.READY);
            return status(issueKey, tracker.issueStatus(endpoint, issueKey));
        } catch (IssueTrackerException e) {
            if (e.kind() == IssueTrackerException.Kind.REJECTED || e.kind() == IssueTrackerException.Kind.FORBIDDEN) {
                String details = e.details().isEmpty() ? "" : " " + String.join(" ; ", e.details()) + ".";
                throw new DomainException(ErrorCode.JIRA_REFUSED, "Jira a refusé la transition de " + issueKey
                        + " : rien n'a changé." + details, e);
            }
            throw e.toDomain();
        }
    }

    /** Transition retenue parmi celles dont le statut d'arrivée se traduit par la cible. */
    static Optional<Transition> choose(List<Transition> transitions, ImplementationStatus target, Optional<String> named,
            StatusMapping mapping) {
        List<Transition> kept = transitions.stream().filter(t -> !t.cancellation())
                .filter(t -> mapping.statusOf(t.toStatus(), t.toCategory()) == target
                        || named.isPresent() && StatusName.same(t.toStatus(), named.get()))
                .toList();
        return kept.stream().min(Comparator.comparingInt(t -> rank(t, target, named)));
    }

    private static int rank(Transition t, ImplementationStatus target, Optional<String> named) {
        if (named.isPresent() && StatusName.same(t.toStatus(), named.get())) {
            return 0;
        }
        if (target == ImplementationStatus.IMPLEMENTED && t.completion()) {
            return 1;
        }
        return 2;
    }

    /** Le seul détour permis : d'un ticket « prêt » vers « implémentée », en passant par « en cours ». */
    private static boolean detourAllowed(IssueStatus current, ImplementationStatus target, StatusMapping mapping) {
        return target == ImplementationStatus.IMPLEMENTED
                && mapping.statusOf(current.status(), current.statusCategory()) == ImplementationStatus.READY;
    }

    private void send(JiraEndpoint endpoint, String issueKey, IssueStatus current, Transition transition,
            boolean assign) {
        if (assign) {
            tasks.assign(endpoint, issueKey, current);
        }
        tracker.transition(endpoint, issueKey, transition.id());
    }

    private TrackerStatus status(String issueKey, IssueStatus status) {
        if (status.status() == null || status.status().isBlank()) {
            // réponse de Jira sans statut : rien à traduire, le dernier statut connu reste
            throw new DomainException(ErrorCode.JIRA_REJECTED, "Jira ne donne pas le statut du ticket " + issueKey + ".");
        }
        return new TrackerStatus(issueKey, status.status(), status.statusCategory(), clock.now());
    }

    /** Nom affiché d'un statut d'implémentation. */
    public static String label(ImplementationStatus status) {
        return switch (status) {
            case DRAFT -> "Brouillon";
            case READY -> "Prête à implémenter";
            case IN_PROGRESS -> "En cours";
            case IMPLEMENTED -> "Implémentée";
        };
    }
}
