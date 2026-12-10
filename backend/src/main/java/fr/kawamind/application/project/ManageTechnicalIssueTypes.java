package fr.kawamind.application.project;

import fr.kawamind.application.jira.JiraAccess;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.jira.IssueType;
import fr.kawamind.domain.port.ClockPort;
import fr.kawamind.domain.port.IssueTracker;
import fr.kawamind.domain.port.ProjectRepository;
import fr.kawamind.domain.port.TechnicalIssueTypesRepository;
import fr.kawamind.domain.project.Project;
import fr.kawamind.domain.project.TechnicalIssueTypes;
import java.util.List;
import java.util.UUID;

/**
 * Rubrique « Stories techniques » des réglages du projet (030, R10) : types de ticket Jira importés
 * comme stories techniques, proposés parmi les types de l'instance Jira.
 */
public class ManageTechnicalIssueTypes {

    /** {@code available} : types du projet Jira, vide si Jira est injoignable ou non configuré. */
    public record View(List<String> issueTypes, List<String> available) {
    }

    private final ProjectRepository projects;
    private final TechnicalIssueTypesRepository types;
    private final JiraAccess jira;
    private final IssueTracker tracker;
    private final ClockPort clock;

    public ManageTechnicalIssueTypes(ProjectRepository projects, TechnicalIssueTypesRepository types, JiraAccess jira,
            IssueTracker tracker, ClockPort clock) {
        this.projects = projects;
        this.types = types;
        this.jira = jira;
        this.tracker = tracker;
        this.clock = clock;
    }

    public View view(UUID projectId) {
        Project project = require(projectId);
        return new View(types.find(projectId).orElse(TechnicalIssueTypes.NONE).issueTypes(), available(project));
    }

    public View save(UUID projectId, List<String> issueTypes) {
        Project project = require(projectId);
        TechnicalIssueTypes saved = TechnicalIssueTypes.of(issueTypes);
        types.save(projectId, saved, clock.now());
        return new View(saved.issueTypes(), available(project));
    }

    /** Types proposés à l'import d'un ticket de ce projet. */
    public TechnicalIssueTypes of(UUID projectId) {
        return types.find(projectId).orElse(TechnicalIssueTypes.NONE);
    }

    private List<String> available(Project project) {
        if (!jira.consented()) {
            return List.of();
        }
        String key = jira.effectiveProject(project);
        if (key == null) {
            return List.of();
        }
        try {
            return jira.target().map(t -> tracker.issueTypes(t.endpoint(), key).stream().map(IssueType::name)
                    .toList()).orElse(List.of());
        } catch (RuntimeException e) {
            // Jira injoignable : la saisie libre reste possible
            return List.of();
        }
    }

    private Project require(UUID projectId) {
        return projects.find(projectId).orElseThrow(() -> new DomainException(ErrorCode.PROJECT_NOT_FOUND));
    }
}
