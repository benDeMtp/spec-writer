package fr.kawamind.application.sprint;

import fr.kawamind.application.jira.JiraAccess;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.jira.IssueFilters;
import fr.kawamind.domain.jira.IssueSort;
import fr.kawamind.domain.jira.JiraLabel;
import fr.kawamind.domain.jira.ListedIssue;
import fr.kawamind.domain.port.JiraLabelRepository;
import fr.kawamind.domain.port.ListedIssues;
import fr.kawamind.domain.port.ProjectRepository;
import fr.kawamind.domain.port.ProjectSprints;
import fr.kawamind.domain.project.Project;
import fr.kawamind.domain.session.StoryProgress;
import fr.kawamind.domain.sprint.Sprint;
import fr.kawamind.domain.sprint.SprintRank;
import fr.kawamind.domain.sprint.SprintSnapshot;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

/**
 * Rubrique « Sprint en cours » de l'accueil (031, US1, research R5, R6) : les tickets du premier
 * niveau des sprints actifs, dans le périmètre du projet, classés par ce qu'ils demandent. Lit l'état
 * local seulement : aucun appel à Jira (SC-004).
 */
public class CurrentSprint {

    /** Tickets lus au plus pour la rubrique : un sprint en compte bien moins. */
    static final int MAX_ITEMS = 500;

    /** Ce que l'accueil peut montrer (contracts/rest-api.md). */
    public enum Availability {
        AVAILABLE,
        NO_AGILE,
        NO_BOARD,
        NOT_READ,
        NO_JIRA
    }

    /** @param progress où en est la story liée ; nul sans story */
    public record Item(ListedIssue issue, StoryProgress progress, SprintRank rank) {
    }

    public record Group(Sprint sprint, List<Item> items) {
    }

    /** @param readAt dernière lecture réussie des sprints ; nulle s'ils n'ont jamais été lus */
    public record View(Availability outcome, Instant readAt, List<Group> sprints) {
    }

    static final Comparator<Item> ORDER = Comparator.comparing(Item::rank)
            .thenComparing(i -> i.issue().key(), ListedIssue.KEY_ORDER);

    private final ProjectRepository projects;
    private final JiraAccess jira;
    private final ListedIssues listed;
    private final ProjectSprints sprints;
    private final JiraLabelRepository labels;

    public CurrentSprint(ProjectRepository projects, JiraAccess jira, ListedIssues listed, ProjectSprints sprints,
            JiraLabelRepository labels) {
        this.projects = projects;
        this.jira = jira;
        this.listed = listed;
        this.sprints = sprints;
        this.labels = labels;
    }

    /** @param progressOf où en est une story, par son identifiant ; nul si elle n'est pas connue */
    public View run(UUID projectId, Function<UUID, StoryProgress> progressOf) {
        Project project = projects.find(projectId).orElseThrow(() -> new DomainException(ErrorCode.PROJECT_NOT_FOUND));
        if (!jira.configured() || jira.effectiveProject(project) == null) {
            return new View(Availability.NO_JIRA, null, List.of());
        }
        Optional<SprintSnapshot> read = sprints.current(projectId);
        if (read.isEmpty()) {
            return new View(Availability.NOT_READ, null, List.of());
        }
        SprintSnapshot snapshot = read.get();
        Availability outcome = Availability.valueOf(snapshot.outcome().name());
        if (snapshot.sprints().isEmpty()) {
            return new View(outcome, snapshot.readAt(), List.of());
        }
        String label = labels == null ? null : labels.find(projectId).map(JiraLabel::value).orElse(null);
        List<Item> items = listed.page(projectId, IssueSort.DEFAULT, new IssueFilters(label, true, false, true), 0,
                MAX_ITEMS).stream().map(issue -> item(issue, progressOf)).toList();
        List<Group> groups = snapshot.sprints().stream().map(sprint -> {
            Set<String> keys = snapshot.members().getOrDefault(sprint.id(), Set.of());
            return new Group(sprint, items.stream().filter(i -> keys.contains(i.issue().key())).sorted(ORDER).toList());
        }).toList();
        return new View(outcome, snapshot.readAt(), groups);
    }

    private static Item item(ListedIssue issue, Function<UUID, StoryProgress> progressOf) {
        StoryProgress progress = issue.sessionId() == null ? null : progressOf.apply(issue.sessionId());
        SprintRank rank = SprintRank.of(issue.statusCategory(), progress);
        // une story liée mais illisible ici n'est pas « à importer »
        return new Item(issue, progress, issue.sessionId() != null && rank == SprintRank.TO_IMPORT ? SprintRank.FOLLOW : rank);
    }
}
