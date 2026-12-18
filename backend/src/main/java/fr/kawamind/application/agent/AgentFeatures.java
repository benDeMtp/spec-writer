package fr.kawamind.application.agent;

import fr.kawamind.application.jira.JiraAccess;
import fr.kawamind.application.jira.ImportJiraIssue;
import fr.kawamind.application.jira.JiraScope;
import fr.kawamind.domain.agent.AgentOperation;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.jira.IssueFilters;
import fr.kawamind.domain.jira.IssueSort;
import fr.kawamind.domain.jira.LinkedJiraTicket;
import fr.kawamind.domain.jira.ListedIssue;
import fr.kawamind.domain.knowledge.KnowledgeKind;
import fr.kawamind.domain.port.KnowledgeIndex;
import fr.kawamind.domain.port.LinkedTicketRepository;
import fr.kawamind.domain.port.ListedIssues;
import fr.kawamind.domain.port.ProjectRepository;
import fr.kawamind.domain.project.Project;
import fr.kawamind.domain.session.ImplementationStatus;
import fr.kawamind.domain.session.StatusMapping;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * Features servies aux agents (034, research R1, R3) : une story de spec-writer, ou un ticket Jira du
 * périmètre à implémenter que personne n'a encore repris. Une feature se désigne par l'identifiant
 * de sa story ou par la clé Jira de son ticket.
 */
public class AgentFeatures {

    /** Au plus autant de tickets servis par projet (vue Jira de l'index). */
    static final int MAX_TICKETS = 500;

    private static final Pattern UUID_FORM = Pattern.compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-"
            + "[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
    private static final Pattern KEY_FORM = Pattern.compile("([A-Z][A-Z0-9_]+)-\\d+");

    /** Ce que désigne l'identifiant donné par l'agent. */
    public sealed interface Ref permits Story, Ticket {
    }

    /** Une story de spec-writer. */
    public record Story(UUID id) implements Ref {
    }

    /** Un ticket servi sans story : son projet, sa ligne de la vue Jira et son statut traduit (033). */
    public record Ticket(UUID projectId, ListedIssue issue, ImplementationStatus status) implements Ref {
    }

    private final ProjectRepository projects;
    private final JiraAccess jira;
    private final LinkedTicketRepository tickets;
    private final ListedIssues listed;
    private final KnowledgeIndex index;
    private final JiraScope scope;
    private final Function<UUID, StatusMapping> mappings;
    /** 034 (R5) : import tel quel à la première écriture d'un agent ; nuls : un ticket n'est que lu. */
    private ImportJiraIssue importer;
    private AgentJournal journal;
    /** Un verrou par clé : deux écritures simultanées ne créent qu'une story (FR-012). */
    private final ConcurrentHashMap<String, Object> locks = new ConcurrentHashMap<>();

    /**
     * @param mappings correspondance effective des statuts d'un projet (033,
     *                 {@code ReconcileStoryStatuses.mapping})
     */
    public AgentFeatures(ProjectRepository projects, JiraAccess jira, LinkedTicketRepository tickets,
            ListedIssues listed, KnowledgeIndex index, JiraScope scope, Function<UUID, StatusMapping> mappings) {
        this.projects = projects;
        this.jira = jira;
        this.tickets = tickets;
        this.listed = listed;
        this.index = index;
        this.scope = scope;
        this.mappings = mappings;
    }

    /** Les écritures d'un agent sur un ticket non repris l'importent tel quel (034, R5). */
    public AgentFeatures withImport(ImportJiraIssue importJiraIssue, AgentJournal agentJournal) {
        this.importer = importJiraIssue;
        this.journal = agentJournal;
        return this;
    }

    /**
     * Story sur laquelle porte une écriture d'un agent : celle désignée, ou celle créée en important tel
     * quel le ticket désigné, inscrite au journal ({@code IMPORT_TICKET}).
     */
    public UUID story(String agentName, String featureId) {
        Ref ref = resolve(featureId);
        if (ref instanceof Story story) {
            return story.id();
        }
        Ticket ticket = (Ticket) ref;
        if (importer == null) {
            throw new DomainException(ErrorCode.NOT_FOUND);
        }
        String key = ticket.issue().key();
        synchronized (locks.computeIfAbsent(key, k -> new Object())) {
            Optional<LinkedJiraTicket> linked = tickets.findByIssueKey(key);
            if (linked.isPresent()) {
                return linked.get().sessionId();
            }
            UUID sessionId = importer.asIs(key, ticket.projectId()).session().id();
            journal.recordTask(agentName, AgentOperation.IMPORT_TICKET, ticket.projectId(), sessionId, key);
            return sessionId;
        }
    }

    /** UUID d'une story, ou clé Jira : la story liée si elle existe, sinon le ticket servi. */
    public Ref resolve(String featureId) {
        String raw = featureId == null ? "" : featureId.strip();
        if (UUID_FORM.matcher(raw).matches()) {
            return new Story(UUID.fromString(raw));
        }
        var key = KEY_FORM.matcher(raw);
        if (!key.matches()) {
            throw notFound(raw);
        }
        Optional<LinkedJiraTicket> linked = tickets.findByIssueKey(raw);
        if (linked.isPresent()) {
            return new Story(linked.get().sessionId());
        }
        DomainException refusal = notFound(raw);
        for (Project project : jiraProjects(key.group(1))) {
            Optional<Ticket> ticket = served(project.id(), false).stream()
                    .filter(t -> t.issue().key().equals(raw)).findFirst();
            if (ticket.isPresent()) {
                return ticket.get();
            }
            if (index.find(project.id(), new KnowledgeIndex.Key(KnowledgeKind.TICKET, raw, 0)).isPresent()
                    && !scope.issue(project.id(), raw)) {
                refusal = new DomainException(ErrorCode.NOT_IN_JIRA_SCOPE, "Le ticket " + raw
                        + " ne porte pas le label du projet : il n'est pas suivi par spec-writer dans Jira.");
            }
        }
        throw refusal;
    }

    /**
     * Tickets servis d'un projet : premier niveau, label du projet, non repris, non terminés, dont le
     * statut traduit est Prête ou En cours ; {@code sprintOnly} : ceux du sprint actif seulement.
     */
    public List<Ticket> served(UUID projectId, boolean sprintOnly) {
        Optional<Project> project = projects.find(projectId);
        if (project.isEmpty() || !jira.configured() || jira.effectiveProject(project.get()) == null) {
            return List.of();
        }
        String label = scope.label(projectId).orElse(null);
        StatusMapping mapping = mappings.apply(projectId);
        return listed.page(projectId, IssueSort.DEFAULT, new IssueFilters(label, false, true, sprintOnly), 0,
                MAX_TICKETS).stream()
                .filter(i -> i.sessionId() == null && i.status() != null)
                .map(i -> new Ticket(projectId, i, mapping.statusOf(i.status(), i.statusCategory())))
                .filter(t -> t.status().toImplement())
                .toList();
    }

    /** Projets reliés à Jira dont la clé effective est {@code prefix}. */
    private List<Project> jiraProjects(String prefix) {
        if (!jira.configured()) {
            return List.of();
        }
        return projects.list().stream().filter(p -> prefix.equals(jira.effectiveProject(p))).toList();
    }

    private static DomainException notFound(String featureId) {
        return new DomainException(ErrorCode.NOT_FOUND, "Aucune feature « " + featureId + " » : donnez l'identifiant "
                + "rendu par list_features ou la clé Jira d'un ticket à implémenter.");
    }
}
