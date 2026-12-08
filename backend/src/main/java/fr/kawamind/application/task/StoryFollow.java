package fr.kawamind.application.task;

import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.jira.JiraEndpoint;
import fr.kawamind.domain.jira.LinkedJiraTicket;
import fr.kawamind.domain.task.TaskWorkflow;
import java.util.Optional;
import java.util.UUID;
import org.jboss.logging.Logger;

/**
 * La story de la feature suit ses tâches dans Jira (023, US4, research R7) : en cours au démarrage
 * si elle était encore à faire ; au statut d'arrivée du projet quand toutes ses tâches sont finies.
 * Un échec ne bloque jamais la tâche : il est rendu à l'agent et écrit au journal, sans rejeu.
 */
public class StoryFollow {

    private static final Logger LOG = Logger.getLogger(StoryFollow.class);
    static final String UNREACHABLE = "Jira est injoignable : la story %s n'a pas été déplacée vers « %s ». "
            + "Faites-la avancer dans Jira.";

    private final TaskDesk desk;
    private final TaskJira jira;

    public StoryFollow(TaskDesk desk, TaskJira jira) {
        this.desk = desk;
        this.jira = jira;
    }

    /** Première prise d'une tâche : la story « à faire » passe en cours ; nulle si rien n'a bougé. */
    public StoryMove started(UUID featureId) {
        Optional<String> key = storyKey(featureId);
        if (key.isEmpty()) {
            return null;
        }
        String to = "en cours";
        try {
            JiraEndpoint endpoint = desk.endpoint(featureId);
            TaskJira.Started started = jira.start(endpoint, key.get(), desk.workflow(featureId));
            return switch (started.result()) {
                case SENT -> new StoryMove(key.get(), StoryMove.Outcome.MOVED, started.status(), started.assignProblem());
                case ALREADY -> null;
                case UNREACHABLE -> failed(key.get(), to, UNREACHABLE.formatted(key.get(), to));
            };
        } catch (DomainException e) {
            return failed(key.get(), to, e.userMessage());
        }
    }

    /** Toutes les tâches finies, ou feature sans tâches implémentée : la story passe au statut d'arrivée. */
    public StoryMove allDone(UUID featureId) {
        Optional<String> key = storyKey(featureId);
        if (key.isEmpty()) {
            return null;
        }
        TaskWorkflow workflow = desk.workflow(featureId);
        if (!workflow.configured()) {
            // jamais fermée par l'outil (FR-018)
            return new StoryMove(key.get(), StoryMove.Outcome.SKIPPED, null, null);
        }
        String to = workflow.arrivalStatus();
        try {
            JiraEndpoint endpoint = desk.endpoint(featureId);
            TaskJira.Move moved = arrive(endpoint, key.get(), workflow);
            return switch (moved.result()) {
                // 023 (US5) : une affectation refusée est dite dans le message, la story a bougé
                case SENT -> new StoryMove(key.get(), StoryMove.Outcome.MOVED, to, moved.assignProblem());
                case ALREADY -> new StoryMove(key.get(), StoryMove.Outcome.ALREADY, to, null);
                case UNREACHABLE -> failed(key.get(), to, UNREACHABLE.formatted(key.get(), to));
            };
        } catch (DomainException e) {
            return failed(key.get(), to, e.userMessage());
        }
    }

    /**
     * Vers le statut d'arrivée ; sans transition directe, une story encore « à faire » dans Jira
     * (statut changé dans l'outil seulement, démarrage manqué) passe d'abord en cours, comme au
     * démarrage, puis repart vers l'arrivée. Aucun autre détour.
     */
    private TaskJira.Move arrive(JiraEndpoint endpoint, String key, TaskWorkflow workflow) {
        try {
            return jira.move(endpoint, key, workflow.completion());
        } catch (DomainException direct) {
            if (direct.code() != ErrorCode.NO_TRANSITION) {
                throw direct;
            }
            TaskJira.Started started = jira.start(endpoint, key, workflow);
            return switch (started.result()) {
                case SENT -> jira.move(endpoint, key, workflow.completion());
                case UNREACHABLE -> new TaskJira.Move(TaskJira.Result.UNREACHABLE, null);
                case ALREADY -> throw direct;
            };
        }
    }

    private Optional<String> storyKey(UUID featureId) {
        return desk.tickets.findBySession(featureId).map(LinkedJiraTicket::issueKey);
    }

    private static StoryMove failed(String key, String to, String message) {
        LOG.warnf("Story %s non déplacée vers « %s » : %s", key, to, message);
        return new StoryMove(key, StoryMove.Outcome.FAILED, to, message);
    }
}
