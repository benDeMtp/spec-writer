package fr.kawamind.application.agent;

import fr.kawamind.application.jira.JiraScope;
import fr.kawamind.domain.agent.AgentOperation;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.jira.LinkedJiraTicket;
import fr.kawamind.domain.jira.ListedIssue;
import fr.kawamind.domain.port.LinkedTicketRepository;
import fr.kawamind.domain.port.ProjectRepository;
import fr.kawamind.domain.port.ProjectSprints;
import fr.kawamind.domain.port.SessionRepository;
import fr.kawamind.domain.port.SpecificationRepository;
import fr.kawamind.domain.port.TrackerStatusRepository;
import fr.kawamind.domain.session.ImplementationStatus;
import fr.kawamind.domain.session.SessionListing;
import fr.kawamind.domain.session.TrackerStatus;
import fr.kawamind.domain.specification.SpecificationVersion;
import fr.kawamind.domain.sprint.Sprint;
import fr.kawamind.domain.sprint.SprintRank;
import fr.kawamind.domain.sprint.SprintSnapshot;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Outil MCP {@code list_features} (FR-025) : les stories « prêtes à implémenter » ou « en cours »
 * d'un projet. Une story sans version y figure sous son nom, {@code written} faux et
 * {@code latestVersion} à 0 (032) : {@code get_feature} rend alors le texte de son ticket (026, R9).
 * 034 : aussi les tickets du périmètre à implémenter que personne n'a repris, désignés par leur clé ;
 * le sprint en cours d'abord.
 */
public class ListFeatures {

    /** Origine d'une feature servie (034). */
    public enum Source {
        STORY,
        TICKET
    }

    /**
     * @param id     identifiant de la story, ou clé Jira d'un ticket non repris
     * @param key    clé du ticket Jira (lié ou non), nulle pour une story locale
     * @param sprint nom du sprint actif qui contient le ticket, nul sinon (031)
     */
    public record Feature(String id, Source source, String key, String title, ImplementationStatus status,
            String trackerStatus, int latestVersion, boolean written, String sprint, Instant updatedAt) {
    }

    /** Ordre hors sprint : la plus récemment modifiée d'abord. */
    private static final Comparator<Feature> RECENT = Comparator.comparing(Feature::updatedAt,
            Comparator.nullsLast(Comparator.reverseOrder()));

    private final ProjectRepository projects;
    private final SessionRepository sessions;
    private final SpecificationRepository versions;
    private final AgentJournal journal;
    /** Périmètre des agents (024, US3). */
    private final JiraScope scope;
    /** 034 : tickets servis, liens, sprints et statuts Jira ; nuls : stories seules, sans sprint. */
    private AgentFeatures tickets;
    private LinkedTicketRepository links;
    private ProjectSprints sprints;
    private TrackerStatusRepository trackers;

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

    /** 034 : sert aussi les tickets non repris, avec le sprint et le statut Jira de chaque feature. */
    public ListFeatures withTickets(AgentFeatures served, LinkedTicketRepository linked, ProjectSprints projectSprints,
            TrackerStatusRepository trackerStatuses) {
        this.tickets = served;
        this.links = linked;
        this.sprints = projectSprints;
        this.trackers = trackerStatuses;
        return this;
    }

    public List<Feature> run(String agentName, UUID projectId) {
        return run(agentName, projectId, false);
    }

    /** @param sprintOnly seulement les features du sprint en cours (034, FR-005) */
    public List<Feature> run(String agentName, UUID projectId, boolean sprintOnly) {
        if (projects.find(projectId).isEmpty()) {
            throw new DomainException(ErrorCode.NOT_FOUND);
        }
        journal.record(agentName, AgentOperation.LIST_FEATURES, projectId, null);
        Optional<SprintSnapshot> snapshot = sprints == null ? Optional.empty() : sprints.current(projectId);
        List<Feature> all = new ArrayList<>();
        sessions.list().stream()
                .filter(s -> s.readable() && projectId.equals(s.projectId()) && s.implementationStatus().toImplement())
                .filter(s -> scope.feature(s.id()))
                .map(s -> story(s, snapshot)).flatMap(Optional::stream).forEach(all::add);
        if (tickets != null) {
            tickets.served(projectId, false).stream().map(t -> ticket(t, snapshot)).forEach(all::add);
        }
        List<Feature> inSprint = all.stream().filter(f -> f.sprint() != null)
                .sorted(Comparator.comparing(ListFeatures::rank)
                        .thenComparing(f -> f.key() == null ? "" : f.key(), ListedIssue.KEY_ORDER))
                .toList();
        if (sprintOnly) {
            return inSprint;
        }
        return Stream.concat(inSprint.stream(), all.stream().filter(f -> f.sprint() == null).sorted(RECENT)).toList();
    }

    /** Rang dans le sprint, comme la rubrique de l'accueil (031) : à reprendre, à rédiger, à suivre. */
    private static SprintRank rank(Feature f) {
        if (f.source() == Source.TICKET) {
            return SprintRank.TO_IMPORT;
        }
        return f.written() ? SprintRank.FOLLOW : SprintRank.TO_WRITE;
    }

    private Optional<Feature> story(SessionListing s, Optional<SprintSnapshot> snapshot) {
        String key = links == null ? null : links.findBySession(s.id()).map(LinkedJiraTicket::issueKey).orElse(null);
        String sprint = sprintOf(snapshot, key);
        String trackerStatus = trackers == null ? null
                : trackers.find(s.id()).map(TrackerStatus::name).orElse(null);
        int latest = versions.lastNumber(s.id());
        if (latest == 0) {
            return Optional.of(new Feature(s.id().toString(), Source.STORY, key, s.name(), s.implementationStatus(),
                    trackerStatus, 0, false, sprint, s.updatedAt()));
        }
        return versions.find(s.id(), latest).map(SpecificationVersion::content)
                .map(c -> new Feature(s.id().toString(), Source.STORY, key, c.title(), s.implementationStatus(),
                        trackerStatus, latest, true, sprint, s.updatedAt()));
    }

    private static Feature ticket(AgentFeatures.Ticket t, Optional<SprintSnapshot> snapshot) {
        ListedIssue issue = t.issue();
        return new Feature(issue.key(), Source.TICKET, issue.key(), issue.title(), t.status(), issue.status(), 0, false,
                sprintOf(snapshot, issue.key()), issue.updatedAt());
    }

    private static String sprintOf(Optional<SprintSnapshot> snapshot, String key) {
        return key == null ? null : snapshot.flatMap(s -> s.sprintOf(key)).map(Sprint::name).orElse(null);
    }
}
