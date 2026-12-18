package fr.kawamind.application.jira;

import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.jira.ConflictDetector;
import fr.kawamind.domain.jira.IssueTrackerException;
import fr.kawamind.domain.jira.JiraIssue;
import fr.kawamind.domain.jira.LinkedJiraTicket;
import fr.kawamind.domain.jira.LinkedJiraTicket.SyncState;
import fr.kawamind.domain.jira.TicketWatch;
import fr.kawamind.domain.jira.TrackedIssue;
import fr.kawamind.domain.port.AgentFeatureReads;
import fr.kawamind.domain.port.ClockPort;
import fr.kawamind.domain.port.IdGenerator;
import fr.kawamind.domain.port.IssueTracker;
import fr.kawamind.domain.port.LinkedTicketRepository;
import fr.kawamind.domain.port.SessionRepository;
import fr.kawamind.domain.port.SpecificationRepository;
import fr.kawamind.domain.port.TaskRepository;
import fr.kawamind.domain.port.TextDiff;
import fr.kawamind.domain.port.TicketWatchRepository;
import fr.kawamind.domain.session.ImplementationStatus;
import fr.kawamind.domain.session.SessionListing;
import fr.kawamind.domain.sync.TicketChanged;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jboss.logging.Logger;

/**
 * Surveillance rapprochée des tickets liés en travail (035, research R4) : relecture groupée par date
 * de modification, relecture complète des seuls tickets touchés, comparaison avec le texte de
 * référence, alerte publiée à chaque nouveau texte.
 */
public class WatchTickets {

    private static final Logger LOG = Logger.getLogger(WatchTickets.class);

    /** Au plus autant de tickets relus par cycle (SC-004). */
    static final int MAX_WORKED = 200;
    static final Duration ACTIVE = Duration.ofHours(24);
    static final Duration AGENT_READ = Duration.ofHours(1);
    static final Duration READ_KEPT = Duration.ofDays(7);

    /**
     * État d'un ticket lié vu par l'interface (contracts/rest-api.md).
     *
     * @param diff     référence → texte Jira, nul sans changement ou sans référence
     * @param jiraText texte Jira actuel quand un changement attend, nul sinon
     */
    public record View(String issueKey, boolean pending, Instant changedAt, boolean referenceKnown, String diff,
            String jiraText, boolean localAhead) {
    }

    private final LinkedTicketRepository tickets;
    private final TicketWatchRepository watches;
    private final SessionRepository sessions;
    private final SpecificationRepository versions;
    private final TaskRepository tasks;
    private final AgentFeatureReads reads;
    private final IssueTracker tracker;
    private final JiraAccess jira;
    private final TicketReferences references;
    private final TextDiff diff;
    private final Consumer<TicketChanged> events;
    private final ClockPort clock;
    private final IdGenerator ids;

    public WatchTickets(LinkedTicketRepository tickets, TicketWatchRepository watches, SessionRepository sessions,
            SpecificationRepository versions, TaskRepository tasks, AgentFeatureReads reads, IssueTracker tracker,
            JiraAccess jira, TicketReferences references, TextDiff diff, Consumer<TicketChanged> events,
            ClockPort clock, IdGenerator ids) {
        this.tickets = tickets;
        this.watches = watches;
        this.sessions = sessions;
        this.versions = versions;
        this.tasks = tasks;
        this.reads = reads;
        this.tracker = tracker;
        this.jira = jira;
        this.references = references;
        this.diff = diff;
        this.events = events;
        this.clock = clock;
        this.ids = ids;
    }

    /**
     * Tickets liés en travail (FR-002) : story non implémentée, et modifiée depuis moins de 24 h, ou en
     * cours, ou dont une tâche est tenue, ou lue par un agent depuis moins d'une heure.
     */
    public List<LinkedJiraTicket> worked() {
        Instant now = clock.now();
        Map<UUID, SessionListing> listed = sessions.list().stream()
                .collect(Collectors.toMap(SessionListing::id, Function.identity(), (a, b) -> a));
        Set<String> read = reads.readSince(now.minus(AGENT_READ));
        return tickets.all().stream()
                .filter(t -> worked(listed.get(t.sessionId()), t, now, read))
                .sorted(Comparator.comparing((LinkedJiraTicket t) -> listed.get(t.sessionId()).updatedAt(),
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(MAX_WORKED)
                .toList();
    }

    private boolean worked(SessionListing s, LinkedJiraTicket t, Instant now, Set<String> read) {
        if (s == null || !s.readable() || s.implementationStatus() == ImplementationStatus.IMPLEMENTED) {
            return false;
        }
        return s.updatedAt() != null && s.updatedAt().isAfter(now.minus(ACTIVE))
                || s.implementationStatus() == ImplementationStatus.IN_PROGRESS
                || read.contains(t.issueKey())
                || tasks.tasks(s.id()).stream().anyMatch(task -> task.holder() != null);
    }

    /** Un cycle : nombre de tickets relus en détail. Jira injoignable : le lot est sauté. */
    public int tick() {
        reads.purgeBefore(clock.now().minus(READ_KEPT));
        List<LinkedJiraTicket> worked = worked();
        if (worked.isEmpty() || !jira.configured()) {
            return 0;
        }
        JiraAccess.Target target;
        try {
            target = jira.require();
        } catch (DomainException e) {
            return 0;
        }
        Map<String, List<LinkedJiraTicket>> byProject = new LinkedHashMap<>();
        worked.forEach(t -> byProject.computeIfAbsent(prefix(t.issueKey()), k -> new ArrayList<>()).add(t));
        int checked = 0;
        for (Map.Entry<String, List<LinkedJiraTicket>> project : byProject.entrySet()) {
            List<LinkedJiraTicket> all = project.getValue();
            for (int from = 0; from < all.size(); from += IssueTracker.KEYS_PER_READ) {
                checked += batch(target, project.getKey(),
                        all.subList(from, Math.min(all.size(), from + IssueTracker.KEYS_PER_READ)));
            }
        }
        return checked;
    }

    private int batch(JiraAccess.Target target, String projectKey, List<LinkedJiraTicket> links) {
        Map<String, Instant> updated;
        try {
            updated = tracker.issuesByKeys(target.endpoint(), projectKey,
                    links.stream().map(LinkedJiraTicket::issueKey).toList()).stream()
                    .collect(Collectors.toMap(TrackedIssue::key, TrackedIssue::updated, (a, b) -> a));
        } catch (IssueTrackerException e) {
            LOG.debugf("Surveillance : lecture de %s impossible (%s)", projectKey, e.kind());
            return 0;
        }
        int checked = 0;
        for (LinkedJiraTicket link : links) {
            Instant date = updated.get(link.issueKey());
            if (date == null) {
                continue;
            }
            Optional<TicketWatch> known = watches.find(link.sessionId());
            if (known.isPresent() && date.equals(known.get().jiraUpdated())) {
                continue;
            }
            try {
                observe(link, GetJiraIssue.read(tracker, target, link.issueKey()), target);
                checked++;
            } catch (DomainException e) {
                LOG.debugf("Surveillance : %s illisible (%s)", link.issueKey(), e.code());
            }
        }
        return checked;
    }

    /** Relecture immédiate du ticket d'une story (FR-003) ; Jira injoignable : erreur rendue. */
    public View check(UUID sessionId) {
        LinkedJiraTicket link = link(sessionId);
        JiraAccess.Target target = jira.require();
        observe(link, GetJiraIssue.read(tracker, target, link.issueKey()), target);
        return view(sessionId);
    }

    /** Dernier état connu, sans appel à Jira. */
    public View view(UUID sessionId) {
        LinkedJiraTicket link = link(sessionId);
        Optional<TicketWatch> known = watches.find(sessionId).filter(w -> w.issueKey().equals(link.issueKey()));
        boolean localAhead = link.syncState() != SyncState.IN_SYNC;
        if (known.isEmpty() || !known.get().pending()) {
            return new View(link.issueKey(), false, null, known.map(TicketWatch::referenceKnown).orElse(false), null,
                    null, localAhead);
        }
        TicketWatch w = known.get();
        String unified = w.referenceKnown() ? diff.unified(w.referenceText(), w.jiraText(), "Référence", "Jira") : null;
        return new View(link.issueKey(), true, w.changedAt(), w.referenceKnown(), unified, w.jiraText(), localAhead);
    }

    /**
     * « Je les intègre moi-même » (FR-010) : le texte Jira actuel devient la référence ; une story rédigée
     * garde ses modifications à envoyer, sans conflit pour ce changement. Rien n'est écrit dans Jira.
     */
    public View integrate(UUID sessionId) {
        LinkedJiraTicket link = link(sessionId);
        if (watches.find(sessionId).filter(TicketWatch::pending).isEmpty()) {
            throw new DomainException(ErrorCode.NO_TICKET_CHANGE);
        }
        JiraAccess.Target target = jira.require();
        JiraIssue issue = GetJiraIssue.read(tracker, target, link.issueKey());
        references.exchanged(sessionId, issue, link.issueUrl());
        if (versions.lastNumber(sessionId) > 0) {
            tickets.save(link.merged(issue.updated(), ConflictDetector.hash(issue.description())));
        }
        return view(sessionId);
    }

    /** Texte du ticket comparé : référence posée au premier passage, changement sinon (R4). */
    private void observe(LinkedJiraTicket link, JiraIssue issue, JiraAccess.Target target) {
        String text = references.text(issue, link.issueUrl());
        Instant now = clock.now();
        Optional<TicketWatch> known = watches.find(link.sessionId()).filter(w -> w.issueKey().equals(link.issueKey()));
        if (known.isEmpty()) {
            if (link.lastKnownUpdated() == null || !issue.updated().isAfter(link.lastKnownUpdated())) {
                watches.save(TicketWatch.start(link.sessionId(), link.issueKey()).exchanged(text, issue.updated(), now));
                return;
            }
            TicketWatch first = TicketWatch.start(link.sessionId(), link.issueKey()).observed(text, issue.updated(), now);
            watches.save(first);
            publish(link);
            return;
        }
        TicketWatch next = known.get().observed(text, issue.updated(), now);
        watches.save(next);
        if (next.pending() && !Objects.equals(text, known.get().jiraText())) {
            publish(link);
        }
    }

    private void publish(LinkedJiraTicket link) {
        sessions.find(link.sessionId()).ifPresent(s -> events.accept(new TicketChanged(ids.next(), s.projectId(),
                s.id(), link.issueKey(), s.name(), clock.now())));
    }

    private LinkedJiraTicket link(UUID sessionId) {
        return tickets.findBySession(sessionId).orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND));
    }

    private static String prefix(String key) {
        return key.substring(0, key.lastIndexOf('-'));
    }
}
