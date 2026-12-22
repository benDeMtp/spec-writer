package fr.kawamind.application.task;

import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.jira.IssueTrackerException;
import fr.kawamind.domain.jira.JiraEndpoint;
import fr.kawamind.domain.jira.TrackedIssue;
import fr.kawamind.domain.port.IssueTracker;
import fr.kawamind.domain.session.Implementation;
import fr.kawamind.domain.session.ImplementationStatus;
import fr.kawamind.domain.task.SpecTask;
import fr.kawamind.domain.task.StatusCategory;
import fr.kawamind.domain.task.Target;
import fr.kawamind.domain.task.TaskProgress;
import fr.kawamind.domain.task.TaskStatus;
import fr.kawamind.domain.task.TaskTracking;
import fr.kawamind.domain.task.TaskWorkflow;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jboss.logging.Logger;

/**
 * Accord des tâches avec Jira (015, R5, R6, R7) : les transitions « à synchroniser » sont rejouées
 * dans l'ordre des tâches, puis les statuts sont relus et s'imposent, et le statut de la
 * spécification suit les tâches si le suivi est actif. Jira injoignable n'est pas une erreur : les
 * derniers statuts connus restent, et l'appelant le signale. À appeler sous le verrou de la session.
 */
public class TaskSync {

    private static final Logger LOG = Logger.getLogger(TaskSync.class);
    /** Préfixe d'un compte rendu dont l'agent n'est plus connu (rejeu après une coupure). */
    static final String REPORT_PREFIX = "Compte rendu de l'agent de code : ";

    private final TaskDesk desk;
    private final TaskJira jira;
    /** Story liée (033) : changée dans Jira, vers l'avant seulement, puis relue ; null : statut local. */
    private fr.kawamind.application.session.StoryStatuses stories;
    private fr.kawamind.application.session.ReconcileStoryStatuses reconcile;

    public TaskSync(TaskDesk desk, TaskJira jira) {
        this.desk = desk;
        this.jira = jira;
    }

    /** 033 (research R4) : le statut d'une story liée suit son ticket, que les tâches font avancer. */
    public TaskSync withStories(fr.kawamind.application.session.StoryStatuses storyStatuses,
            fr.kawamind.application.session.ReconcileStoryStatuses reconcileStatuses) {
        this.stories = storyStatuses;
        this.reconcile = reconcileStatuses;
        return this;
    }

    /** Rejoue puis relit ; vrai si Jira n'a pas pu être joint. Sans tâche créée, aucun appel. */
    public boolean refresh(UUID sessionId) {
        List<SpecTask> created = desk.tasks.tasks(sessionId).stream().filter(SpecTask::isCreated).toList();
        if (created.isEmpty()) {
            return false;
        }
        JiraEndpoint endpoint;
        try {
            endpoint = desk.endpoint(sessionId);
        } catch (DomainException e) {
            // Jira n'est plus configuré ou plus consenti : les statuts connus restent
            return true;
        }
        boolean unreachable = replay(sessionId, endpoint) || reread(sessionId, endpoint);
        applyStatus(sessionId);
        return unreachable;
    }

    /** Transitions et commentaires en attente ; vrai si Jira est injoignable. Un refus lève l'attente. */
    boolean replay(UUID sessionId, JiraEndpoint endpoint) {
        for (SpecTask task : desk.tasks.tasks(sessionId)) {
            if (!task.isPending()) {
                continue;
            }
            SpecTask current = task;
            if (current.pendingTarget() != null) {
                try {
                    // 023 (research R5) : une fin rejouée vise le statut d'arrivée réglé au moment du rejeu
                    Target target = current.pendingTarget() == TaskStatus.DONE ? desk.workflow(sessionId).completion()
                            : new Target.Category(StatusCategory.of(current.pendingTarget()));
                    if (jira.moveTo(endpoint, current.jiraKey(), target)
                            == TaskJira.Result.UNREACHABLE) {
                        return true;
                    }
                } catch (DomainException refused) {
                    LOG.warnf("Transition en attente de %s refusée par Jira (%s) : le statut de Jira s'impose",
                            current.jiraKey(), refused.code());
                }
                current = current.transitionSynced();
                desk.tasks.update(current);
            }
            if (current.pendingComment()) {
                try {
                    if (jira.comment(endpoint, current.jiraKey(), desk.markup.toWiki(REPORT_PREFIX + current.report()))
                            == TaskJira.Result.UNREACHABLE) {
                        return true;
                    }
                } catch (DomainException refused) {
                    LOG.warnf("Compte rendu en attente de %s refusé par Jira (%s)", current.jiraKey(), refused.code());
                }
                desk.tasks.update(current.synced());
            }
        }
        return false;
    }

    /** Relit les statuts par paquets de 50 clés ; une clé absente devient introuvable (R6). */
    boolean reread(UUID sessionId, JiraEndpoint endpoint) {
        List<SpecTask> created = desk.tasks.tasks(sessionId).stream().filter(SpecTask::isCreated).toList();
        Map<String, TrackedIssue> found = new HashMap<>();
        try {
            for (int i = 0; i < created.size(); i += IssueTracker.KEYS_PER_READ) {
                List<String> keys = created.subList(i, Math.min(created.size(), i + IssueTracker.KEYS_PER_READ))
                        .stream().map(SpecTask::jiraKey).toList();
                desk.tracker.issuesByKeys(endpoint, TaskDesk.project(keys.get(0)), keys)
                        .forEach(issue -> found.put(issue.key(), issue));
            }
        } catch (IssueTrackerException e) {
            if (TaskJira.unreachable(e)) {
                return true;
            }
            LOG.warnf("Relecture des sous-tâches refusée par Jira (%s)", e.kind());
            return true;
        }
        Map<UUID, String> descriptions = desk.tasks.descriptions(sessionId);
        Map<UUID, String> types = desk.tasks.issueTypes(sessionId);
        TaskWorkflow workflow = desk.workflow(sessionId);
        UUID projectId = desk.labelling == null ? null
                : desk.sessions.find(sessionId).map(s -> s.projectId()).orElse(null);
        for (SpecTask task : created) {
            TrackedIssue issue = found.get(task.jiraKey());
            if (issue != null && projectId != null) {
                // 024 (FR-013) : un label posé ou retiré à la main dans Jira est vu dès la relecture
                desk.labelling.read(projectId, issue.key(), issue.labels());
            }
            String description = issue == null ? descriptions.get(task.id()) : description(issue);
            if (!Objects.equals(description, descriptions.get(task.id()))) {
                desk.tasks.describe(task.id(), description);
            }
            String type = issue == null ? types.get(task.id()) : issueType(issue);
            if (!Objects.equals(type, types.get(task.id()))) {
                desk.tasks.type(task.id(), type);
            }
            SpecTask read;
            if (issue == null) {
                read = task.read(TaskStatus.MISSING, null, desk.clock.now());
            } else {
                // 038 : une fois la tâche créée, Jira fait foi pour le résultat attendu
                // 023 (US2) : un statut fini du projet compte comme terminé, quelle que soit sa catégorie
                read = task.followingJira(description).read(
                        workflow.statusOf(issue.status(), issue.statusCategory()).orElse(task.status()),
                        issue.status(),
                        desk.clock.now());
            }
            if (!read.equals(task)) {
                desk.tasks.update(read);
            }
        }
        return false;
    }

    /** Description en Markdown, nulle si vide, coupée à {@link SpecTask#MAX_DESCRIPTION}. */
    static String description(TrackedIssue issue) {
        String text = issue.description() == null ? "" : issue.description().strip();
        if (text.isEmpty()) {
            return null;
        }
        String cut = "\n\n[description tronquée]";
        return text.length() <= SpecTask.MAX_DESCRIPTION ? text
                : text.substring(0, SpecTask.MAX_DESCRIPTION - cut.length()) + cut;
    }

    /** Libellé du type dans Jira (022), nul si vide, coupé à {@link SpecTask#MAX_ISSUE_TYPE}. */
    static String issueType(TrackedIssue issue) {
        String type = issue.issueType() == null ? "" : issue.issueType().strip();
        if (type.isEmpty()) {
            return null;
        }
        return type.length() <= SpecTask.MAX_ISSUE_TYPE ? type : type.substring(0, SpecTask.MAX_ISSUE_TYPE);
    }

    /** Le statut de la spécification suit les tâches, sauf suivi suspendu ou brouillon (R7). */
    public void applyStatus(UUID sessionId) {
        applyStatus(sessionId, true);
    }

    /**
     * 033 : {@code moveStory} faux quand un agent prend ou termine une tâche : le suivi de la story
     * (023) fait alors le mouvement et le rapporte ; le statut est seulement relu.
     */
    public void applyStatus(UUID sessionId, boolean moveStory) {
        if (desk.tasks.tracking(sessionId) == TaskTracking.SUSPENDED) {
            return;
        }
        Optional<ImplementationStatus> computed = TaskProgress.status(desk.tasks.tasks(sessionId));
        Optional<Implementation> current = desk.sessions.implementation(sessionId);
        if (stories != null && desk.tickets.findBySession(sessionId).isPresent()) {
            follow(sessionId, moveStory ? computed : Optional.empty(), current);
            return;
        }
        if (computed.isEmpty() || current.isEmpty() || current.get().status() == ImplementationStatus.DRAFT) {
            return;
        }
        Implementation next = current.get().change(computed.get(), ImplementationStatus.Actor.TASKS, true,
                desk.clock.now());
        if (!next.equals(current.get())) {
            desk.sessions.saveImplementation(sessionId, next);
        }
    }

    /** 033 : après un mouvement de la story par son suivi (023), son statut est relu dans Jira. */
    public void storyMoved(UUID sessionId) {
        if (reconcile != null && desk.tickets.findBySession(sessionId).isPresent()) {
            reconcile.refresh(sessionId);
        }
    }

    /**
     * Story liée (033) : les tâches la font avancer dans Jira, jamais reculer (une tâche rouverte ne
     * rouvre pas le ticket) ; le statut est ensuite celui du ticket, relu.
     */
    private void follow(UUID sessionId, Optional<ImplementationStatus> computed, Optional<Implementation> current) {
        if (computed.isPresent() && current.isPresent()
                && computed.get().ordinal() > current.get().status().ordinal()
                // 023 (FR-018) : sans statut d'arrivée réglé, les tâches ne ferment jamais la story
                && (computed.get() != ImplementationStatus.IMPLEMENTED || desk.workflow(sessionId).configured())) {
            try {
                stories.change(sessionId, computed.get(), ImplementationStatus.Actor.TASKS, true);
                return;
            } catch (DomainException e) {
                LOG.warnf("La story n'a pas suivi ses tâches dans Jira : %s", e.userMessage());
            }
        }
        reconcile.refresh(sessionId);
    }
}
