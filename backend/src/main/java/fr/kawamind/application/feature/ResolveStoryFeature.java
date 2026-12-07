package fr.kawamind.application.feature;

import fr.kawamind.application.jira.JiraAccess;
import fr.kawamind.application.settings.ConfluenceAccess;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.feature.ConfluenceAddresses;
import fr.kawamind.domain.feature.FeaturePageRef;
import fr.kawamind.domain.feature.FeatureReason;
import fr.kawamind.domain.feature.StoryFeature;
import fr.kawamind.domain.jira.IssueTrackerException;
import fr.kawamind.domain.jira.LinkedJiraTicket;
import fr.kawamind.domain.port.ClockPort;
import fr.kawamind.domain.port.ConfluenceClient;
import fr.kawamind.domain.port.ConfluenceClient.ConfluenceException;
import fr.kawamind.domain.port.EpicLookup;
import fr.kawamind.domain.port.LinkedTicketRepository;
import fr.kawamind.domain.port.SessionRepository;
import fr.kawamind.domain.port.StoryFeatureRepository;
import fr.kawamind.domain.session.Session;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import org.jboss.logging.Logger;

/**
 * Feature d'une story (029, R1, R2, R4, R7) : l'Epic du ticket lié, lu seul même dans un autre projet
 * Jira, puis la page Confluence vers laquelle il pointe. Plusieurs pages : aucune n'est retenue
 * d'office. Un choix ou un écart de l'utilisateur l'emporte toujours.
 */
public class ResolveStoryFeature {

    private static final Logger LOG = Logger.getLogger(ResolveStoryFeature.class);
    /** Âge au-delà duquel l'ouverture d'une story relance la résolution (R7). */
    public static final Duration REFRESH_AFTER = Duration.ofMinutes(5);

    /** Feature gardée et vrai si une résolution tourne en arrière-plan. */
    public record Current(StoryFeature feature, boolean refreshing) {
    }

    private final SessionRepository sessions;
    private final LinkedTicketRepository linked;
    private final JiraAccess jira;
    private final EpicLookup epics;
    private final ConfluenceAccess confluence;
    private final ConfluenceClient client;
    private final ReadFeaturePage pages;
    private final StoryFeatureRepository features;
    private final ClockPort clock;
    private final Executor background;
    private final Set<UUID> running = ConcurrentHashMap.newKeySet();

    public ResolveStoryFeature(SessionRepository sessions, LinkedTicketRepository linked, JiraAccess jira,
            EpicLookup epics, ConfluenceAccess confluence, ConfluenceClient client, ReadFeaturePage pages,
            StoryFeatureRepository features, ClockPort clock, Executor background) {
        this.sessions = sessions;
        this.linked = linked;
        this.jira = jira;
        this.epics = epics;
        this.confluence = confluence;
        this.client = client;
        this.pages = pages;
        this.features = features;
        this.clock = clock;
        this.background = background;
    }

    /**
     * Dernière résolution gardée, tout de suite ; plus vieille que {@link #REFRESH_AFTER} ou absente,
     * une résolution est lancée en arrière-plan. La story doit être du projet donné.
     */
    public Current current(UUID projectId, UUID sessionId) {
        Session session = story(projectId, sessionId);
        Optional<StoryFeature> kept = features.find(sessionId);
        boolean old = kept.map(f -> f.checkedAt().plus(REFRESH_AFTER).isBefore(clock.now())).orElse(true);
        if (!old) {
            return new Current(kept.get(), false);
        }
        if (kept.isEmpty()) {
            // première ouverture : la résolution est faite tout de suite, la story n'a encore rien à montrer
            return new Current(run(session), false);
        }
        boolean started = refreshLater(session);
        return new Current(kept.get(), started || running.contains(sessionId));
    }

    /** Résout la feature maintenant et la garde. */
    public StoryFeature run(UUID projectId, UUID sessionId) {
        return run(story(projectId, sessionId));
    }

    /** Feature retrouvée par l'Epic, en oubliant un choix ou un écart de l'utilisateur (FR-009). */
    public StoryFeature automatic(UUID projectId, UUID sessionId) {
        Session session = story(projectId, sessionId);
        StoryFeature resolved = automatic(session, clock.now());
        features.save(resolved);
        return resolved;
    }

    /** Projet de la story, qui doit exister et appartenir au projet donné s'il l'est. */
    public UUID projectOf(UUID projectId, UUID sessionId) {
        return story(projectId, sessionId).projectId();
    }

    StoryFeature run(Session session) {
        Instant now = clock.now();
        Optional<StoryFeature> kept = features.find(session.id());
        StoryFeature resolved;
        if (kept.isPresent() && kept.get().mode() != fr.kawamind.domain.feature.FeatureMode.AUTO) {
            resolved = recheck(session.projectId(), kept.get(), now);
        } else {
            resolved = automatic(session, now);
        }
        features.save(resolved);
        return resolved;
    }

    private boolean refreshLater(Session session) {
        if (!running.add(session.id())) {
            return false;
        }
        try {
            background.execute(() -> {
                try {
                    run(session);
                } catch (RuntimeException e) {
                    LOG.infof("Feature : résolution impossible (%s)", e.getClass().getSimpleName());
                } finally {
                    running.remove(session.id());
                }
            });
            return true;
        } catch (RuntimeException e) {
            running.remove(session.id());
            return false;
        }
    }

    /** Choix ou écart gardé : seule la page choisie est revérifiée (FR-010, FR-021). */
    private StoryFeature recheck(UUID projectId, StoryFeature kept, Instant now) {
        if (kept.page() == null) {
            return kept.withCheckedAt(now);
        }
        ReadFeaturePage.Outcome read = pages.read(projectId, kept.page().pageId());
        return read.status() == ReadFeaturePage.Status.UNREADABLE ? kept.unreadable(now) : kept.readable(now);
    }

    private StoryFeature automatic(Session session, Instant now) {
        UUID id = session.id();
        Optional<LinkedJiraTicket> ticket = linked.findBySession(id);
        if (ticket.isEmpty()) {
            return StoryFeature.none(id, FeatureReason.NO_TICKET, null, now);
        }
        Optional<JiraAccess.Target> target = jira.consented() ? jira.target() : Optional.empty();
        if (target.isEmpty()) {
            return StoryFeature.none(id, FeatureReason.JIRA_NOT_CONFIGURED, null, now);
        }
        Optional<ConfluenceClient.Endpoint> wiki = confluence.endpoint();
        if (wiki.isEmpty()) {
            return StoryFeature.none(id, FeatureReason.CONFLUENCE_NOT_CONFIGURED, null, now);
        }
        StoryFeature.Epic epic;
        List<String> addresses = new ArrayList<>();
        try {
            Optional<String> epicKey = epics.epicKeyOf(target.get().endpoint(), ticket.get().issueKey());
            if (epicKey.isEmpty()) {
                return StoryFeature.none(id, FeatureReason.NO_EPIC, null, now);
            }
            EpicLookup.Epic read;
            try {
                read = epics.epic(target.get().endpoint(), epicKey.get());
            } catch (IssueTrackerException e) {
                if (e.kind() == IssueTrackerException.Kind.FORBIDDEN || e.kind() == IssueTrackerException.Kind.NOT_FOUND) {
                    return StoryFeature.none(id, FeatureReason.EPIC_UNREADABLE,
                            new StoryFeature.Epic(epicKey.get(), null), now);
                }
                throw e;
            }
            epic = new StoryFeature.Epic(read.key(), read.summary());
            // liens distants d'abord, puis adresses de la description (R2)
            for (String url : epics.remoteLinks(target.get().endpoint(), read.key())) {
                if (ConfluenceAddresses.looksLikePage(url)) {
                    addresses.add(url);
                }
            }
            if (addresses.isEmpty()) {
                addresses.addAll(ConfluenceAddresses.in(read.description()));
            }
        } catch (IssueTrackerException e) {
            // Jira injoignable : la dernière résolution reste, sans rien inventer (FR-020)
            LOG.infof("Feature : Jira indisponible (%s)", e.kind());
            return features.find(id).map(f -> f.withCheckedAt(now))
                    .orElse(StoryFeature.none(id, FeatureReason.EPIC_UNREADABLE, null, now));
        }
        Map<String, FeaturePageRef> candidates = new LinkedHashMap<>();
        boolean otherHost = false;
        for (String url : addresses) {
            if (!ConfluenceAddresses.sameHost(url, wiki.get().serverUrl())) {
                otherHost = true;
                continue;
            }
            try {
                String pageId = client.resolve(wiki.get(), url);
                candidates.computeIfAbsent(pageId, k -> new FeaturePageRef(k, title(session.projectId(), k)));
            } catch (ConfluenceException e) {
                if (e.failure() == ConfluenceClient.Failure.OTHER_HOST) {
                    otherHost = true;
                }
            }
        }
        if (candidates.isEmpty()) {
            return StoryFeature.none(id, otherHost ? FeatureReason.OTHER_HOST : FeatureReason.NO_PAGE, epic, now);
        }
        if (candidates.size() > 1) {
            return StoryFeature.ambiguous(id, epic, List.copyOf(candidates.values()), now);
        }
        FeaturePageRef only = candidates.values().iterator().next();
        ReadFeaturePage.Outcome read = pages.read(session.projectId(), only.pageId());
        if (read.status() == ReadFeaturePage.Status.UNREADABLE) {
            return StoryFeature.found(id, epic, only, now).unreadable(now);
        }
        FeaturePageRef page = read.page() == null ? only : new FeaturePageRef(only.pageId(), read.page().title());
        return StoryFeature.found(id, epic, page, now);
    }

    /** Titre d'une candidate, lu dans le cache des pages ou à Confluence ; la page reste listée sinon. */
    private String title(UUID projectId, String pageId) {
        try {
            ReadFeaturePage.Outcome read = pages.read(projectId, pageId);
            return read.page() == null ? null : read.page().title();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private Session story(UUID projectId, UUID sessionId) {
        Session session = sessions.find(sessionId).orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND));
        if (projectId != null && !projectId.equals(session.projectId())) {
            throw new DomainException(ErrorCode.NOT_FOUND);
        }
        return session;
    }
}
