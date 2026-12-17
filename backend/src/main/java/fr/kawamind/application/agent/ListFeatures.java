package fr.kawamind.application.agent;

import fr.kawamind.application.jira.JiraScope;
import fr.kawamind.domain.agent.AgentOperation;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.port.ProjectRepository;
import fr.kawamind.domain.port.SessionRepository;
import fr.kawamind.domain.port.SpecificationRepository;
import fr.kawamind.domain.session.ImplementationStatus;
import fr.kawamind.domain.session.SessionListing;
import fr.kawamind.domain.specification.SpecificationVersion;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Outil MCP {@code list_features} (FR-025) : les stories « prêtes à implémenter » ou « en cours »
 * d'un projet. Une story sans version y figure sous son nom, {@code written} faux et
 * {@code latestVersion} à 0 (032) : {@code get_feature} rend alors le texte de son ticket (026, R9).
 */
public class ListFeatures {

    public record Feature(UUID id, String title, ImplementationStatus status, int latestVersion, boolean written,
            Instant updatedAt) {
    }

    private final ProjectRepository projects;
    private final SessionRepository sessions;
    private final SpecificationRepository versions;
    private final AgentJournal journal;
    /** Périmètre des agents (024, US3). */
    private final JiraScope scope;

    public ListFeatures(ProjectRepository projects, SessionRepository sessions, SpecificationRepository versions,
            AgentJournal journal) {
        this(projects, sessions, versions, journal, JiraScope.OPEN);
    }

    public ListFeatures(ProjectRepository projects, SessionRepository sessions, SpecificationRepository versions,
            AgentJournal journal, JiraScope scope) {
        this.scope = scope;
        this.projects = projects;
        this.sessions = sessions;
        this.versions = versions;
        this.journal = journal;
    }

    public List<Feature> run(String agentName, UUID projectId) {
        if (projects.find(projectId).isEmpty()) {
            throw new DomainException(ErrorCode.NOT_FOUND);
        }
        journal.record(agentName, AgentOperation.LIST_FEATURES, projectId, null);
        return sessions.list().stream()
                .filter(s -> s.readable() && projectId.equals(s.projectId()) && s.implementationStatus().toImplement())
                .filter(s -> scope.feature(s.id()))
                .map(this::feature).flatMap(Optional::stream).toList();
    }

    private Optional<Feature> feature(SessionListing s) {
        int latest = versions.lastNumber(s.id());
        if (latest == 0) {
            return Optional.of(new Feature(s.id(), s.name(), s.implementationStatus(), 0, false, s.updatedAt()));
        }
        return versions.find(s.id(), latest).map(SpecificationVersion::content)
                .map(c -> new Feature(s.id(), c.title(), s.implementationStatus(), latest, true, s.updatedAt()));
    }
}
