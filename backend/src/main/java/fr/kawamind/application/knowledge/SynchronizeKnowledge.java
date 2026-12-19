package fr.kawamind.application.knowledge;

import fr.kawamind.application.jira.JiraAccess;
import fr.kawamind.application.knowledge.IndexationProgress.Step;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.jira.IssueTrackerException;
import fr.kawamind.domain.jira.JiraEndpoint;
import fr.kawamind.domain.jira.TrackedIssue;
import fr.kawamind.domain.jira.TrackedIssuePage;
import fr.kawamind.domain.knowledge.ArchElement;
import fr.kawamind.domain.knowledge.KnowledgeItem;
import fr.kawamind.domain.knowledge.KnowledgeKind;
import fr.kawamind.domain.knowledge.KnowledgeSource;
import fr.kawamind.domain.port.ArchitectureReader;
import fr.kawamind.domain.port.ClockPort;
import fr.kawamind.domain.port.DocSourceRepository;
import fr.kawamind.domain.port.DocumentFileStates;
import fr.kawamind.domain.port.DocumentFolder;
import fr.kawamind.domain.port.DocumentationReader;
import fr.kawamind.domain.port.DocumentationReader.Section;
import fr.kawamind.domain.port.EmbeddingPort;
import fr.kawamind.domain.port.IssueTracker;
import fr.kawamind.domain.port.KnowledgeIndex;
import fr.kawamind.domain.port.KnowledgeIndex.Key;
import fr.kawamind.domain.port.KnowledgeSourceRepository;
import fr.kawamind.domain.port.ProjectRepository;
import fr.kawamind.domain.port.ProjectSprints;
import fr.kawamind.domain.port.SourceAdrReader;
import fr.kawamind.domain.port.SourceRootRepository;
import fr.kawamind.domain.port.SourceTree;
import fr.kawamind.domain.port.SprintReader;
import fr.kawamind.domain.sprint.SprintSnapshot;
import fr.kawamind.domain.port.TicketLabels;
import fr.kawamind.domain.port.TicketLinkRepository;
import fr.kawamind.domain.project.DocSource;
import fr.kawamind.domain.project.Project;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jboss.logging.Logger;

/**
 * Synchronise l'index de connaissance d'un projet (FR-033, research.md R20) : tickets Jira,
 * sections et ADR de la documentation, modèle d'architecture, puis vecteurs. Une étape en erreur
 * n'arrête pas les suivantes ; ce qui est indexé avant une interruption est gardé. Seuls les
 * éléments dont l'empreinte change sont réécrits et revectorisés.
 */
public class SynchronizeKnowledge {

    public enum Mode { FULL, INCREMENTAL }

    static final int JIRA_PAGE = 50;
    static final int EMBEDDING_BATCH = 32;
    /** Texte transmis au modèle : au-delà, le modèle tronque de toute façon (512 jetons). */
    static final int EMBEDDING_TEXT = 2_000;

    /** Raison d'une erreur inattendue d'étape (005). */
    static final String UNEXPECTED = "UNEXPECTED";
    /** Avertissement : fichiers d'un dossier de documents ignorés pour leur format (006). */
    static final String IGNORED_FORMAT = "IGNORED_FORMAT";
    /** Avertissement : fichiers d'un dossier d'ADR des sources non lus (trop gros, binaires, 036). */
    static final String SKIPPED_FILES = "SKIPPED_FILES";
    private static final String DOCUMENTS_PREFIX = "docs:";
    private static final Logger LOG = Logger.getLogger(SynchronizeKnowledge.class);

    private final ProjectRepository projects;
    private final KnowledgeSourceRepository sources;
    private final DocSourceRepository docSources;
    private final DocumentationReader reader;
    private final DocumentFolder folder;
    private final DocumentFileStates fileStates;
    private final ArchitectureReader architecture;
    private final JiraAccess jira;
    private final IssueTracker tracker;
    private final TicketLinkRepository links;
    private final KnowledgeIndex index;
    private final EmbeddingPort embedding;
    private final ClockPort clock;
    /** Racines Confluence (016) ; sans elle, leurs pages indexées sont gardées sans relecture. */
    private final ConfluenceIndexation confluence;
    /** Labels des tickets (024, research R2) ; sans lui (null), ils ne sont pas gardés. */
    private final TicketLabels labels;
    /** Suites d'un ticket supprimé dans Jira (024, R8 : tâches, liens) ; sans lui (null), l'index seul. */
    private final java.util.function.BiConsumer<UUID, Set<String>> deleted;
    /** 033 : statuts des stories liées relus dans l'index après la synchronisation Jira d'un projet. */
    private java.util.function.Consumer<UUID> statuses;
    /** Raison d'une liste de tickets vide face à un index rempli (024, FR-021). */
    static final String EMPTY_KEYS = "EMPTY_KEYS";
    /** 031 (research R3) : les sprints n'ont pas pu être lus ; l'état connu est gardé. */
    static final String SPRINTS_UNREADABLE = "SPRINTS_UNREADABLE";
    private final SprintReader sprintReader;
    private final ProjectSprints sprints;
    /** 036 : ADR des racines de sources ; sans eux (null), l'étape n'existe pas. */
    private SourceRootRepository roots;
    private SourceAdrReader sourceAdrs;
    private SourceTree.Limits sourceLimits;

    public SynchronizeKnowledge(ProjectRepository projects, KnowledgeSourceRepository sources,
            DocSourceRepository docSources, DocumentationReader reader, DocumentFolder folder,
            DocumentFileStates fileStates, ArchitectureReader architecture, JiraAccess jira, IssueTracker tracker,
            TicketLinkRepository links, KnowledgeIndex index, EmbeddingPort embedding, ClockPort clock,
            ConfluenceIndexation confluence) {
        this(projects, sources, docSources, reader, folder, fileStates, architecture, jira, tracker, links, index,
                embedding, clock, confluence, null);
    }

    public SynchronizeKnowledge(ProjectRepository projects, KnowledgeSourceRepository sources,
            DocSourceRepository docSources, DocumentationReader reader, DocumentFolder folder,
            DocumentFileStates fileStates, ArchitectureReader architecture, JiraAccess jira, IssueTracker tracker,
            TicketLinkRepository links, KnowledgeIndex index, EmbeddingPort embedding, ClockPort clock,
            ConfluenceIndexation confluence, TicketLabels labels) {
        this(projects, sources, docSources, reader, folder, fileStates, architecture, jira, tracker, links, index,
                embedding, clock, confluence, labels, null);
    }

    public SynchronizeKnowledge(ProjectRepository projects, KnowledgeSourceRepository sources,
            DocSourceRepository docSources, DocumentationReader reader, DocumentFolder folder,
            DocumentFileStates fileStates, ArchitectureReader architecture, JiraAccess jira, IssueTracker tracker,
            TicketLinkRepository links, KnowledgeIndex index, EmbeddingPort embedding, ClockPort clock,
            ConfluenceIndexation confluence, TicketLabels labels,
            java.util.function.BiConsumer<UUID, Set<String>> deleted) {
        this(projects, sources, docSources, reader, folder, fileStates, architecture, jira, tracker, links, index,
                embedding, clock, confluence, labels, deleted, null, null);
    }

    /** 031 : avec la lecture des sprints actifs du projet à chaque synchronisation Jira. */
    public SynchronizeKnowledge(ProjectRepository projects, KnowledgeSourceRepository sources,
            DocSourceRepository docSources, DocumentationReader reader, DocumentFolder folder,
            DocumentFileStates fileStates, ArchitectureReader architecture, JiraAccess jira, IssueTracker tracker,
            TicketLinkRepository links, KnowledgeIndex index, EmbeddingPort embedding, ClockPort clock,
            ConfluenceIndexation confluence, TicketLabels labels,
            java.util.function.BiConsumer<UUID, Set<String>> deleted, SprintReader sprintReader,
            ProjectSprints sprints) {
        this.sprintReader = sprintReader;
        this.sprints = sprints;
        this.deleted = deleted;
        this.labels = labels;
        this.projects = projects;
        this.sources = sources;
        this.docSources = docSources;
        this.reader = reader;
        this.folder = folder;
        this.fileStates = fileStates;
        this.architecture = architecture;
        this.jira = jira;
        this.tracker = tracker;
        this.links = links;
        this.index = index;
        this.embedding = embedding;
        this.clock = clock;
        this.confluence = confluence;
    }

    public SynchronizeKnowledge(ProjectRepository projects, KnowledgeSourceRepository sources,
            DocSourceRepository docSources, DocumentationReader reader, DocumentFolder folder,
            DocumentFileStates fileStates, ArchitectureReader architecture, JiraAccess jira, IssueTracker tracker,
            TicketLinkRepository links, KnowledgeIndex index, EmbeddingPort embedding, ClockPort clock) {
        this(projects, sources, docSources, reader, folder, fileStates, architecture, jira, tracker, links, index,
                embedding, clock, null);
    }

    public void run(UUID projectId, Mode mode, IndexationProgress progress) {
        run(projectId, mode, IndexationScope.ALL, progress);
    }

    /**
     * Sources choisies (005, US2) : seules elles sont lues ; la documentation ne retire rien et la
     * date de synchronisation ne change pas, sauf pour toutes les sources.
     */
    public void run(UUID projectId, Mode mode, IndexationScope scope, IndexationProgress listener) {
        Project project = projects.find(projectId).orElseThrow(() -> new DomainException(ErrorCode.PROJECT_NOT_FOUND));
        KnowledgeSource source = sources.find(projectId);
        Instant now = clock.now();
        SourceTracking progress = new SourceTracking(listener);
        List<KnowledgeIndex.Fingerprint> before = index.fingerprints(projectId);

        EmbeddingPort.State model = prepareModel(progress);
        Instant mark = scope.jira() ? jira(project, source, mode, progress) : source.jiraMark();
        documentation(projectId, scope, mode, progress);
        if (scope.sources()) {
            sourceAdrs(projectId, progress);
        }
        KnowledgeSource read;
        try {
            read = scope.architecture() ? architecture(source, mode, progress) : source;
        } catch (RuntimeException | LinkageError e) {
            if (cancelling(progress, e)) {
                throw e;
            }
            unexpected(progress, IndexationError.Kind.ARCHITECTURE, source.workspace(), e);
            read = source;
        }
        // la source a pu changer pendant la synchronisation : seule l'empreinte du workspace lu s'applique
        KnowledgeSource latest = sources.find(projectId);
        KnowledgeSource kept = Objects.equals(latest.workspace(), read.workspace())
                && Objects.equals(latest.ownership(), read.ownership())
                        ? latest.withArchitectureHash(read.architectureHash())
                        : latest;
        sources.save(scope.all() ? kept.synced(mark, now) : kept.withJiraMark(mark));
        report(projectId, scope, source, before, progress);
        if (model == EmbeddingPort.State.READY) {
            try {
                vectors(projectId, progress);
            } catch (RuntimeException | LinkageError e) {
                if (cancelling(progress, e)) {
                    throw e;
                }
                unexpected(progress, IndexationError.Kind.MODEL, null, e);
            }
        }
    }

    // ---------- Bilan par source (017) ----------

    /**
     * Bilan de chaque source relue (FR-008) : différence d'empreintes de ses éléments avant et après.
     * Jira compte s'il a été lu (configuré, accordé, projet Jira connu), l'architecture si un workspace
     * est déclaré. Une source en erreur rapporte son motif au lieu d'un bilan.
     */
    private void report(UUID projectId, IndexationScope scope, KnowledgeSource source,
            List<KnowledgeIndex.Fingerprint> before, SourceTracking progress) {
        List<KnowledgeIndex.Fingerprint> after = index.fingerprints(projectId);
        if (progress.steps.contains(Step.JIRA)) {
            report(progress, IndexationScope.JIRA, progress.failure(IndexationError.Kind.JIRA, null),
                    SourceChanges.between(before, after, f -> f.key().kind() == KnowledgeKind.TICKET));
        }
        for (DocSource doc : docSources.list(projectId).stream().filter(scope::includes).toList()) {
            String prefix = doc.kind() == DocSource.Kind.DOCUMENTS ? DocumentFolder.prefix(doc) : null;
            report(progress, doc.id().toString(), progress.failure(IndexationError.Kind.SOURCE, doc.location()),
                    SourceChanges.between(before, after, f -> prefix != null
                            ? f.key().ref().startsWith(prefix)
                            : doc.id().equals(f.sourceId())));
        }
        if (progress.steps.contains(Step.SOURCES)) {
            String failure = roots.list(projectId).stream()
                    .map(r -> progress.failure(IndexationError.Kind.SOURCE, r.location())).filter(Objects::nonNull)
                    .findFirst().orElse(null);
            report(progress, IndexationScope.SOURCES, failure, SourceChanges.between(before, after,
                    f -> f.key().ref().startsWith(SourceAdrReader.PREFIX)));
        }
        if (scope.architecture() && source.workspace() != null) {
            report(progress, IndexationScope.ARCHITECTURE, progress.failure(IndexationError.Kind.ARCHITECTURE, null),
                    SourceChanges.between(before, after, f -> f.key().kind() == KnowledgeKind.ARCH_ELEMENT));
        }
    }

    private static void report(IndexationProgress progress, String key, String failure,
            fr.kawamind.domain.sync.SourceChange change) {
        if (failure != null) {
            progress.sourceFailed(key, failure);
        } else {
            progress.sourceDone(key, change);
        }
    }

    /** Suivi transmis tel quel, qui retient en plus les étapes et les erreurs de chaque source. */
    private static final class SourceTracking implements IndexationProgress {
        private final IndexationProgress delegate;
        final Set<Step> steps = java.util.EnumSet.noneOf(Step.class);
        private final List<IndexationError> errors = new ArrayList<>();

        SourceTracking(IndexationProgress delegate) {
            this.delegate = delegate;
        }

        /** Motif de la première erreur de la sorte (et du lieu, s'il est donné) ; {@code null} sans erreur. */
        String failure(IndexationError.Kind kind, String location) {
            return errors.stream().filter(e -> e.kind() == kind)
                    .filter(e -> location == null || location.equals(e.location())).map(IndexationError::reason)
                    .findFirst().orElse(null);
        }

        @Override
        public void step(Step step, int total) {
            steps.add(step);
            delegate.step(step, total);
        }

        @Override
        public void advance(String current, int done, int total) {
            delegate.advance(current, done, total);
        }

        @Override
        public void error(IndexationError error) {
            errors.add(error);
            delegate.error(error);
        }

        @Override
        public void tickets(TicketSummary summary) {
            delegate.tickets(summary);
        }

        @Override
        public void sourceDone(String sourceKey, fr.kawamind.domain.sync.SourceChange change) {
            delegate.sourceDone(sourceKey, change);
        }

        @Override
        public void sourceFailed(String sourceKey, String errorCode) {
            delegate.sourceFailed(sourceKey, errorCode);
        }

        @Override
        public boolean cancelled() {
            return delegate.cancelled();
        }
    }

    /** Sources proposées au choix d'une réindexation : celles que l'indexation lirait (005, R5). */
    public List<IndexableSource> sources(UUID projectId) {
        Project project = projects.find(projectId).orElseThrow(() -> new DomainException(ErrorCode.PROJECT_NOT_FOUND));
        List<IndexableSource> out = new ArrayList<>();
        String projectKey = jira.configured() && jira.consented() && jira.target().isPresent()
                ? jira.effectiveProject(project)
                : null;
        if (projectKey != null) {
            out.add(new IndexableSource(IndexationScope.JIRA, IndexableSource.Kind.JIRA, "Jira " + projectKey));
        }
        docSources.list(projectId).forEach(d -> out.add(new IndexableSource(d.id().toString(),
                IndexableSource.Kind.DOCUMENTATION, d.kind() == DocSource.Kind.CONFLUENCE && d.title() != null
                        ? "Confluence : " + d.title() : d.location())));
        if (hasRoots(projectId)) {
            out.add(new IndexableSource(IndexationScope.SOURCES, IndexableSource.Kind.SOURCES, "Sources du code (ADR)"));
        }
        String workspace = sources.find(projectId).workspace();
        if (workspace != null) {
            out.add(new IndexableSource(IndexationScope.ARCHITECTURE, IndexableSource.Kind.ARCHITECTURE, workspace));
        }
        return out;
    }

    /** Sources choisies validées contre celles du projet. */
    public IndexationScope scope(UUID projectId, List<String> ids) {
        return IndexationScope.of(ids, docSources.list(projectId), hasRoots(projectId));
    }

    private boolean hasRoots(UUID projectId) {
        return sourceAdrs != null && !roots.list(projectId).isEmpty();
    }

    // ---------- Modèle ----------

    private EmbeddingPort.State prepareModel(IndexationProgress progress) {
        progress.step(Step.MODEL, 0);
        EmbeddingPort.State state = embedding.prepare(new EmbeddingPort.Progress() {
            @Override
            public void advanced(long done, long total) {
                progress.advance(null, (int) (done / 1_048_576), (int) (total / 1_048_576));
            }

            @Override
            public boolean cancelled() {
                return progress.cancelled();
            }
        });
        checkCancelled(progress);
        if (state != EmbeddingPort.State.READY) {
            progress.error(new IndexationError(IndexationError.Kind.MODEL, null, state.name(), null,
                    "Modèle d'embedding indisponible : recherche par les termes seuls."));
        }
        return state;
    }

    // ---------- Jira ----------

    /**
     * Tickets modifiés depuis le repère ; renvoie le nouveau repère. En mode complet avec repère, les
     * tickets fermés déjà indexés ne sont pas relus (research.md R1 de 003) : la requête ne ramène
     * que les ouverts et les modifiés, puis la liste des clés donne les absents de l'index, lus par
     * clé, et les supprimés, retirés. Sans repère, tout est relu (relecture unique, FR-008 de 003).
     */
    private void reconcileStatuses(UUID projectId) {
        if (statuses == null) {
            return;
        }
        try {
            statuses.accept(projectId);
        } catch (RuntimeException e) {
            // le statut des stories se relira à la prochaine synchronisation ou à leur ouverture
            LOG.warnf(e, "Connaissance : statuts des stories non relus");
        }
    }

    /** 033 (research R5) : appelé après chaque synchronisation Jira réussie d'un projet. */
    /** 036 : lecture des ADR versionnés dans les racines de sources du projet. */
    public SynchronizeKnowledge withSourceAdrs(SourceRootRepository roots, SourceAdrReader reader,
            SourceTree.Limits limits) {
        this.roots = roots;
        this.sourceAdrs = reader;
        this.sourceLimits = limits;
        return this;
    }

    public SynchronizeKnowledge withStatuses(java.util.function.Consumer<UUID> reconcile) {
        this.statuses = reconcile;
        return this;
    }

    private Instant jira(Project project, KnowledgeSource source, Mode mode, IndexationProgress progress) {
        Instant mark = source.jiraMark();
        if (!jira.configured() || !jira.consented()) {
            return mark;
        }
        Optional<JiraAccess.Target> target = jira.target();
        String projectKey = jira.effectiveProject(project);
        if (target.isEmpty() || projectKey == null) {
            return mark;
        }
        progress.step(Step.JIRA, 0);
        if (mark == null) {
            LOG.info("Connaissance : relecture de tous les tickets (pas de repère de synchronisation)");
        }
        JiraEndpoint endpoint = target.get().endpoint();
        boolean keepClosed = mode == Mode.FULL && mark != null;
        Reading reading = new Reading(project.id(), progress, mark);
        int removed = 0;
        int keptClosed = 0;
        try {
            Instant since = mode == Mode.FULL && !keepClosed ? null : mark;
            int startAt = 0;
            while (true) {
                checkCancelled(progress);
                TrackedIssuePage page = keepClosed
                        ? tracker.searchOpenOrUpdatedSince(endpoint, projectKey, since, startAt, JIRA_PAGE)
                        : tracker.searchUpdatedSince(endpoint, projectKey, since, startAt, JIRA_PAGE);
                page.issues().forEach(issue -> reading.read(issue, page.total(), true));
                if (page.last()) {
                    break;
                }
                startAt = page.startAt() + page.issues().size();
            }
            // 024 (US5, research R8) : à chaque synchronisation, les tickets supprimés dans Jira sont retirés
            checkCancelled(progress);
            Set<String> keys = new LinkedHashSet<>(tracker.listKeys(endpoint, projectKey));
            Set<String> indexed = index.hashes(project.id(), KnowledgeKind.TICKET).keySet().stream().map(Key::ref)
                    .collect(Collectors.toCollection(LinkedHashSet::new));
            if (keys.isEmpty() && !indexed.isEmpty()) {
                // garde-fou (FR-021) : une liste vide face à un index rempli est une perte d'accès, pas une purge
                LOG.warnf("Connaissance : Jira ne rend aucun ticket pour %s, rien n'est retiré de l'index", projectKey);
                progress.error(new IndexationError(IndexationError.Kind.JIRA, projectKey, EMPTY_KEYS, null,
                        "Jira ne rend aucun ticket pour ce projet : rien n'a été retiré de l'index. Vérifiez les droits "
                                + "du jeton sur le projet."));
            } else {
                Set<String> closed = mode == Mode.FULL ? index.closedTickets(project.id()) : Set.of();
                if (keepClosed) {
                    readMissing(endpoint, projectKey, keys, closed, reading);
                }
                Set<String> gone = indexed.stream().filter(k -> !keys.contains(k))
                        .collect(Collectors.toCollection(LinkedHashSet::new));
                Set<Key> keep = keys.stream().map(k -> new Key(KnowledgeKind.TICKET, k, 0)).collect(Collectors.toSet());
                removed = index.retain(project.id(), KnowledgeKind.TICKET, keep);
                links.retain(project.id(), keys);
                if (labels != null) {
                    labels.retain(project.id(), keys);
                }
                if (removed > 0) {
                    LOG.infof("Connaissance : %d ticket(s) supprimé(s) de Jira retiré(s) de l'index", removed);
                }
                if (deleted != null && !gone.isEmpty()) {
                    deleted.accept(project.id(), gone);
                }
                readSprints(endpoint, projectKey, project.id(), keys, progress);
                if (mode == Mode.FULL) {
                    keptClosed = (int) closed.stream().filter(keys::contains).filter(k -> !reading.keys.contains(k))
                            .count();
                }
            }
            reconcileStatuses(project.id());
        } catch (IssueTrackerException e) {
            LOG.warnf("Connaissance : Jira non synchronisé (%s)", e.kind());
            progress.error(new IndexationError(IndexationError.Kind.JIRA, projectKey, e.kind().name(), null,
                    "Jira n'a pas pu être synchronisé."));
        } catch (RuntimeException | LinkageError e) {
            if (cancelling(progress, e)) {
                throw e;
            }
            unexpected(progress, IndexationError.Kind.JIRA, projectKey, e);
            // erreur inattendue : le repère reste celui d'avant l'étape (005, FR-003)
            return mark;
        } finally {
            // le bilan est transmis même en erreur ou interruption : ce qui a déjà été fait
            TicketSummary summary = new TicketSummary(reading.keys.size(), keptClosed, removed);
            progress.tickets(summary);
            LOG.infof("Connaissance : %d ticket(s) relu(s), %d fermé(s) gardé(s), %d retiré(s)", summary.read(),
                    summary.keptClosed(), summary.removed());
        }
        // le repère n'avance que jusqu'au dernier ticket lu par la requête
        return reading.mark;
    }

    /**
     * Sprints actifs du projet (031, research R2, R3), réduits aux tickets du projet. Une erreur de
     * Jira garde l'état connu et le dit, sans arrêter la synchronisation des tickets.
     */
    private void readSprints(JiraEndpoint endpoint, String projectKey, UUID projectId, Set<String> keys,
            IndexationProgress progress) {
        if (sprintReader == null || sprints == null) {
            return;
        }
        checkCancelled(progress);
        try {
            SprintSnapshot read = sprintReader.read(endpoint, projectKey);
            Map<Long, Set<String>> members = new HashMap<>();
            read.members().forEach((id, inSprint) -> members.put(id,
                    inSprint.stream().filter(keys::contains).collect(Collectors.toSet())));
            SprintSnapshot kept = new SprintSnapshot(read.outcome(), read.sprints(), members, read.readAt());
            sprints.replace(projectId, kept);
            LOG.infof("Connaissance : sprints %s, %d sprint(s) actif(s), %d ticket(s)", kept.outcome(),
                    kept.sprints().size(), members.values().stream().mapToInt(Set::size).sum());
        } catch (IssueTrackerException e) {
            LOG.warnf("Connaissance : sprints non lus (%s), l'état connu est gardé", e.kind());
            progress.error(new IndexationError(IndexationError.Kind.JIRA, projectKey, SPRINTS_UNREADABLE, null,
                    "Les sprints du projet n'ont pas pu être lus : la dernière information connue est gardée."));
        }
    }

    /**
     * Lit par clé, par lots, les tickets absents de l'index et les tickets indexés ouverts que la
     * requête n'a pas ramenés (statut indexé faux) ; cette lecture n'avance pas le repère.
     */
    private void readMissing(JiraEndpoint endpoint, String projectKey, Set<String> keys, Set<String> closed,
            Reading reading) {
        Set<String> indexed = index.hashes(reading.projectId, KnowledgeKind.TICKET).keySet().stream().map(Key::ref)
                .collect(Collectors.toSet());
        List<String> missing = keys.stream().filter(k -> !reading.keys.contains(k))
                .filter(k -> !indexed.contains(k) || !closed.contains(k)).toList();
        for (int from = 0; from < missing.size(); from += IssueTracker.KEYS_PER_READ) {
            checkCancelled(reading.progress);
            List<String> batch = missing.subList(from, Math.min(from + IssueTracker.KEYS_PER_READ, missing.size()));
            tracker.issuesByKeys(endpoint, projectKey, batch).forEach(issue -> reading.read(issue, missing.size(), false));
        }
    }

    /** Tickets lus pendant l'étape Jira : écriture dans l'index, liens, avancement et repère. */
    private final class Reading {
        final UUID projectId;
        final IndexationProgress progress;
        final Set<String> keys = new HashSet<>();
        Instant mark;

        Reading(UUID projectId, IndexationProgress progress, Instant mark) {
            this.projectId = projectId;
            this.progress = progress;
            this.mark = mark;
        }

        void read(TrackedIssue issue, int total, boolean advancesMark) {
            index.save(ticket(projectId, issue), null, null);
            // réécrits à chaque relecture : un lien ne change pas le texte indexé (research.md R29)
            links.replace(projectId, issue.key(), issue.links());
            if (labels != null) {
                labels.replace(projectId, issue.key(), issue.labels());
            }
            if (advancesMark && issue.updated() != null && (mark == null || issue.updated().isAfter(mark))) {
                mark = issue.updated();
            }
            keys.add(issue.key());
            progress.advance(issue.key(), keys.size(), total);
        }
    }

    private static KnowledgeItem ticket(UUID projectId, TrackedIssue issue) {
        String title = issue.summary() == null || issue.summary().isBlank() ? issue.key() : issue.summary().strip();
        String body = issue.description() == null ? "" : issue.description();
        return KnowledgeItem.ticket(projectId, issue.key(), truncate(title, KnowledgeItem.MAX_TITLE),
                truncate(body, KnowledgeItem.MAX_BODY), issue.status(), issue.statusCategory(), issue.issueType(),
                issue.updated(), null);
    }

    // ---------- Documentation ----------

    private void documentation(UUID projectId, IndexationScope scope, Mode mode, IndexationProgress progress) {
        List<DocSource> declared = docSources.list(projectId).stream().filter(scope::includes).toList();
        if (declared.isEmpty()) {
            return;
        }
        progress.step(Step.DOCUMENTATION, 0);
        Map<Key, String> sections = index.hashes(projectId, KnowledgeKind.DOC_SECTION);
        Map<Key, String> adrs = index.hashes(projectId, KnowledgeKind.ADR);
        Set<Key> keepSections = new HashSet<>();
        Set<Key> keepAdrs = new HashSet<>();
        boolean complete = true;
        List<DocSource> roots = declared.stream().filter(d -> d.kind() == DocSource.Kind.CONFLUENCE).toList();
        for (DocSource source : declared) {
            if (source.kind() == DocSource.Kind.CONFLUENCE) {
                continue;
            }
            checkCancelled(progress);
            try {
                if (source.kind() == DocSource.Kind.DOCUMENTS) {
                    documents(projectId, source, mode, progress);
                } else {
                    complete &= document(projectId, source, progress, sections, adrs, keepSections, keepAdrs);
                }
            } catch (RuntimeException | LinkageError e) {
                if (cancelling(progress, e)) {
                    throw e;
                }
                unexpected(progress, IndexationError.Kind.SOURCE, source.location(), e);
                complete = false;
            }
        }
        complete &= confluence(projectId, roots, mode, progress, keepSections, keepAdrs);
        // chaque source lue en entier a déjà remplacé ses éléments (document) ; ce retrait global,
        // après une lecture complète de toutes les sources, emporte en plus les éléments sans source
        if (complete && scope.all()) {
            // les éléments des dossiers de documents sont retirés par leur source (documents)
            index.hashes(projectId, KnowledgeKind.DOC_SECTION).keySet().stream().filter(SynchronizeKnowledge::fromFolder)
                    .forEach(keepSections::add);
            // ceux des racines de sources (036) le sont par leur étape (sourceAdrs)
            index.hashes(projectId, KnowledgeKind.ADR).keySet().stream()
                    .filter(k -> fromFolder(k) || k.ref().startsWith(SourceAdrReader.PREFIX)).forEach(keepAdrs::add);
            index.retain(projectId, KnowledgeKind.DOC_SECTION, keepSections);
            index.retain(projectId, KnowledgeKind.ADR, keepAdrs);
        }
    }

    /** Racines Confluence (016) : leurs pages lues ou gardées s'ajoutent à ce qui reste indexé. */
    private boolean confluence(UUID projectId, List<DocSource> roots, Mode mode, IndexationProgress progress,
            Set<Key> keepSections, Set<Key> keepAdrs) {
        if (roots.isEmpty()) {
            return true;
        }
        if (confluence == null) {
            return false;
        }
        try {
            ConfluenceIndexation.Outcome outcome = confluence.run(projectId, roots, mode, progress);
            keepSections.addAll(outcome.sections());
            keepAdrs.addAll(outcome.adrs());
            return outcome.complete();
        } catch (RuntimeException | LinkageError e) {
            if (cancelling(progress, e)) {
                throw e;
            }
            unexpected(progress, IndexationError.Kind.SOURCE, roots.getFirst().location(), e);
            return false;
        }
    }

    // ---------- ADR des racines de sources (036) ----------

    /**
     * ADR versionnés dans les racines de sources (research.md R5) : relus à chaque passage, réécrits
     * s'ils changent ; une racine lue en entier retire ses ADR disparus, une racine illisible ou lue en
     * partie garde les siens ; les ADR d'une racine retirée du projet sont supprimés.
     */
    private void sourceAdrs(UUID projectId, IndexationProgress progress) {
        if (sourceAdrs == null) {
            return;
        }
        List<fr.kawamind.domain.sources.SourceRoot> declared = roots.list(projectId);
        Map<Key, String> existing = index.hashes(projectId, KnowledgeKind.ADR);
        Set<String> known = declared.stream().map(r -> SourceAdrReader.prefix(r.id())).collect(Collectors.toSet());
        existing.keySet().stream().filter(k -> k.ref().startsWith(SourceAdrReader.PREFIX))
                .filter(k -> known.stream().noneMatch(k.ref()::startsWith)).forEach(k -> index.delete(projectId, k));
        if (declared.isEmpty()) {
            return;
        }
        progress.step(Step.SOURCES, declared.size());
        int done = 0;
        for (fr.kawamind.domain.sources.SourceRoot root : declared) {
            checkCancelled(progress);
            progress.advance(root.location(), done++, declared.size());
            try {
                sourceRoot(projectId, root, existing, progress);
            } catch (RuntimeException | LinkageError e) {
                if (cancelling(progress, e)) {
                    throw e;
                }
                unexpected(progress, IndexationError.Kind.SOURCE, root.location(), e);
            }
        }
    }

    private void sourceRoot(UUID projectId, fr.kawamind.domain.sources.SourceRoot root, Map<Key, String> existing,
            IndexationProgress progress) {
        SourceAdrReader.Result read = sourceAdrs.read(root, sourceLimits, progress::cancelled);
        checkCancelled(progress);
        if (read.problem() != null) {
            progress.error(new IndexationError(IndexationError.Kind.SOURCE, root.location(), read.problem().name(), null,
                    null));
            return;
        }
        if (!read.skipped().isEmpty()) {
            progress.error(new IndexationError(IndexationError.Kind.WARNING, root.location(), SKIPPED_FILES, null,
                    read.skipped().size() + " fichier(s) d'ADR ignoré(s) : trop gros, binaire ou illisible"));
        }
        Set<Key> keep = new HashSet<>();
        for (DocumentationReader.Page page : read.pages()) {
            for (Section section : page.sections()) {
                KnowledgeItem item = item(projectId, section, page.updatedAt());
                Key key = Key.of(item);
                keep.add(key);
                if (!item.contentHash().equals(existing.get(key))) {
                    index.save(item, null, null);
                }
            }
        }
        if (read.complete()) {
            index.retainUnder(projectId, SourceAdrReader.prefix(root.id()), keep);
        }
    }

    private static boolean fromFolder(Key key) {
        return key.ref().startsWith(DOCUMENTS_PREFIX);
    }

    /**
     * Dossier de documents (006, research.md R3) : seuls les documents nouveaux ou changés (taille,
     * date) sont lus, sauf en indexation complète ; un document en échec garde son indexation
     * précédente et sera relu ; les éléments des documents disparus ou exclus sont retirés, sauf
     * lecture incomplète (dossier illisible, limite atteinte).
     */
    private void documents(UUID projectId, DocSource source, Mode mode, IndexationProgress progress) {
        DocumentFolder.Scan scan = folder.scan(source);
        if (scan.problem() != null) {
            progress.error(new IndexationError(IndexationError.Kind.SOURCE, source.location(), scan.problem().name(), null,
                    null));
            return;
        }
        if (!scan.ignored().isEmpty()) {
            progress.error(new IndexationError(IndexationError.Kind.WARNING, source.location(), IGNORED_FORMAT, null,
                    scan.ignored().size() + " fichier(s) ignoré(s) : format non pris en charge"));
        }
        Map<String, DocumentFileStates.FileState> known = fileStates.of(source.id());
        Map<String, DocumentFileStates.FileState> next = new LinkedHashMap<>();
        Map<Key, String> existing = new HashMap<>(index.hashes(projectId, KnowledgeKind.DOC_SECTION));
        existing.putAll(index.hashes(projectId, KnowledgeKind.ADR));
        Set<Key> keep = new HashSet<>();
        int done = 0;
        for (DocumentFolder.FileEntry file : scan.retained()) {
            checkCancelled(progress);
            progress.advance(file.path(), done++, scan.retained().size());
            DocumentFileStates.FileState state = new DocumentFileStates.FileState(file.size(), file.modifiedAt());
            String ref = DocumentFolder.ref(source, file.path());
            if (mode == Mode.INCREMENTAL && state.equals(known.get(file.path()))) {
                keep.addAll(itemsOf(existing.keySet(), ref));
                next.put(file.path(), state);
                continue;
            }
            DocumentFolder.Reading reading = folder.read(source, file.path());
            if (reading.failure() != null) {
                progress.error(new IndexationError(IndexationError.Kind.PAGE, file.path(), reading.failure().name(), null,
                        null));
                keep.addAll(itemsOf(existing.keySet(), ref));
                continue;
            }
            for (Section section : reading.page().sections()) {
                // date de modification du fichier, déjà lue pour l'incrémental (016, FR-012)
                KnowledgeItem item = item(projectId, section, file.modifiedAt());
                Key key = Key.of(item);
                keep.add(key);
                if (changed(item, existing.get(key))) {
                    index.save(item, null, null);
                }
            }
            next.put(file.path(), state);
        }
        if (scan.limitReached()) {
            progress.error(new IndexationError(IndexationError.Kind.SOURCE, source.location(),
                    DocumentationReader.UnreadReason.LIMIT_REACHED.name(), null, null));
            Map<String, DocumentFileStates.FileState> merged = new LinkedHashMap<>(known);
            merged.putAll(next);
            fileStates.replace(source.id(), merged);
            return;
        }
        index.retainUnder(projectId, DocumentFolder.prefix(source), keep);
        fileStates.replace(source.id(), next);
    }

    /** Éléments d'un document : sa référence, ou ses sections {@code ref#n}. */
    private static List<Key> itemsOf(Set<Key> keys, String ref) {
        return keys.stream().filter(k -> k.ref().equals(ref) || k.ref().startsWith(ref + "#")).toList();
    }

    /**
     * Lit une source de documentation. Lue en entier, elle remplace ses éléments : une page retirée,
     * renommée ou renumérotée ne laisse pas de reste (010). Faux si la lecture est incomplète : ses
     * éléments précédents restent.
     */
    private boolean document(UUID projectId, DocSource source, IndexationProgress progress, Map<Key, String> sections,
            Map<Key, String> adrs, Set<Key> keepSections, Set<Key> keepAdrs) {
        boolean complete = true;
        DocumentationReader.Result read = reader.read(source, new DocumentationReader.Listener() {
            @Override
            public void reading(String location, int done, int total) {
                progress.advance(location, done, total);
            }

            @Override
            public boolean cancelled() {
                return progress.cancelled();
            }
        });
        checkCancelled(progress);
        Set<Key> readKeys = new HashSet<>();
        for (DocumentationReader.Page page : read.pages()) {
            for (Section section : page.sections()) {
                KnowledgeItem item = item(projectId, section, page.updatedAt());
                Key key = Key.of(item);
                boolean adr = item.kind() == KnowledgeKind.ADR;
                (adr ? keepAdrs : keepSections).add(key);
                readKeys.add(key);
                if (changed(item, (adr ? adrs : sections).get(key))) {
                    index.save(item, null, null);
                }
            }
        }
        for (DocumentationReader.Unread unread : read.unread()) {
            if (unread.reason() == DocumentationReader.UnreadReason.NOT_ANTORA) {
                continue;
            }
            boolean wholeSource = read.pages().isEmpty();
            complete &= !wholeSource && unread.reason() != DocumentationReader.UnreadReason.LIMIT_REACHED;
            progress.error(new IndexationError(wholeSource ? IndexationError.Kind.SOURCE : IndexationError.Kind.PAGE,
                unread.location(), unread.reason().name(), unread.httpStatus(), null));
        }
        if (complete) {
            index.replaceSource(projectId, source.id(), readKeys);
        }
        return complete;
    }

    /**
     * Élément à réécrire : contenu changé, ou date de mise à jour connue, qui complète les éléments
     * indexés avant 016 (une réécriture au même contenu garde son vecteur).
     */
    static boolean changed(KnowledgeItem item, String indexedHash) {
        return !item.contentHash().equals(indexedHash) || item.sourceUpdatedAt() != null;
    }

    private KnowledgeItem item(UUID projectId, Section section, Instant updatedAt) {
        String title = truncate(section.title(), KnowledgeItem.MAX_TITLE);
        String body = truncate(section.body(), KnowledgeItem.MAX_BODY);
        if (section.kind() == KnowledgeKind.ADR) {
            return KnowledgeItem.adr(projectId, section.ref(), section.chunk(), title, body, section.adr(), updatedAt,
                    null);
        }
        return KnowledgeItem.docSection(projectId, section.ref(), section.chunk(), title, body, section.role(),
                updatedAt, null);
    }

    // ---------- Architecture ----------

    private KnowledgeSource architecture(KnowledgeSource source, Mode mode, IndexationProgress progress) {
        if (source.workspace() == null) {
            return source;
        }
        progress.step(Step.ARCHITECTURE, 0);
        checkCancelled(progress);
        ArchitectureReader.Result read = architecture.read(source.workspace(), source.ownership());
        if (read.failed()) {
            ArchitectureReader.Problem p = read.problem();
            progress.error(new IndexationError(IndexationError.Kind.ARCHITECTURE,
                    p.file() == null ? source.workspace() : p.file() + (p.line() == null ? "" : ":" + p.line()),
                    "PARSE_ERROR", null, p.message()));
            // le modèle précédent est gardé
            return source;
        }
        for (ArchitectureReader.Problem w : read.warnings()) {
            progress.error(new IndexationError(IndexationError.Kind.WARNING,
                    w.file() + (w.line() == null ? "" : ":" + w.line()), "SCRIPT_IGNORED", null, w.message()));
        }
        if (!read.warnings().isEmpty()) {
            LOG.warnf("Connaissance : %d script(s) du modèle d'architecture ignoré(s)", read.warnings().size());
        }
        if (mode == Mode.INCREMENTAL && read.hash() != null && read.hash().equals(source.architectureHash())) {
            return source;
        }
        UUID projectId = source.projectId();
        Map<Key, String> known = index.hashes(projectId, KnowledgeKind.ARCH_ELEMENT);
        Set<Key> keep = new HashSet<>();
        int done = 0;
        for (ArchElement element : read.model().elements()) {
            KnowledgeItem item = KnowledgeItem.archElement(projectId, element, null, null);
            keep.add(Key.of(item));
            index.save(item, null, null);
            progress.advance(element.name(), ++done, read.model().elements().size());
        }
        index.retain(projectId, KnowledgeKind.ARCH_ELEMENT, keep);
        index.replaceArchitecture(projectId, read.model());
        LOG.infof("Connaissance : architecture lue (%d éléments, %d relations, %d déploiements, %d nouveaux)",
                read.model().elements().size(), read.model().relations().size(), read.model().deployments().size(),
                keep.stream().filter(k -> !known.containsKey(k)).count());
        return source.withArchitectureHash(read.hash());
    }

    // ---------- Vecteurs ----------

    /** Vectorise les éléments sans vecteur du modèle courant (nouveaux, modifiés, ou autre modèle). */
    private void vectors(UUID projectId, IndexationProgress progress) {
        String model = embedding.modelId();
        int done = 0;
        boolean stepped = false;
        while (true) {
            checkCancelled(progress);
            List<KnowledgeItem> batch = index.withoutVector(projectId, model, EMBEDDING_BATCH);
            if (batch.isEmpty()) {
                return;
            }
            if (!stepped) {
                progress.step(Step.EMBEDDING, 0);
                stepped = true;
            }
            List<float[]> vectors = embedding.passages(batch.stream().map(SynchronizeKnowledge::text).toList());
            if (vectors.size() != batch.size()) {
                progress.error(new IndexationError(IndexationError.Kind.MODEL, null, "EMBEDDING_FAILED", null,
                        "Vecteurs non calculés : recherche par les termes seuls."));
                return;
            }
            for (int i = 0; i < batch.size(); i++) {
                index.saveVector(projectId, Key.of(batch.get(i)), vectors.get(i), model);
                progress.advance(batch.get(i).title(), ++done, 0);
            }
        }
    }

    static String text(KnowledgeItem item) {
        return truncate(item.title() + "\n" + item.body(), EMBEDDING_TEXT);
    }

    // ---------- Outils ----------

    /** Vrai si l'erreur vient d'une annulation : elle n'est pas une erreur d'étape (005, FR-005). */
    private static boolean cancelling(IndexationProgress progress, Throwable e) {
        return e instanceof IndexationProgress.Cancelled || progress.cancelled() || Thread.currentThread().isInterrupted();
    }

    /**
     * Erreur inattendue d'une étape (005, research.md R1) : journalisée avec sa pile, signalée dans le
     * détail sans contenu, les étapes suivantes continuent.
     */
    private static void unexpected(IndexationProgress progress, IndexationError.Kind kind, String location, Throwable e) {
        LOG.error("Connaissance : erreur inattendue à l'étape " + kind, e);
        progress.error(new IndexationError(kind, location, UNEXPECTED, null,
                "Erreur inattendue (" + e.getClass().getSimpleName() + ")"));
    }

    private static void checkCancelled(IndexationProgress progress) {
        if (progress.cancelled() || Thread.currentThread().isInterrupted()) {
            throw new IndexationProgress.Cancelled();
        }
    }

    private static String truncate(String text, int max) {
        if (text == null) {
            return "";
        }
        return text.length() <= max ? text : text.substring(0, max);
    }
}
