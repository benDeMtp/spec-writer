package fr.kawamind.application.knowledge;

import fr.kawamind.application.jira.JiraAccess;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.knowledge.ArchScope;
import fr.kawamind.domain.knowledge.KnowledgeItem;
import fr.kawamind.domain.knowledge.Provenance;
import fr.kawamind.domain.knowledge.Reliability;
import fr.kawamind.domain.knowledge.SourceOrigin;
import fr.kawamind.domain.knowledge.KnowledgeKind;
import fr.kawamind.domain.knowledge.KnowledgeSource;
import fr.kawamind.domain.port.EmbeddingPort;
import fr.kawamind.domain.port.KnowledgeIndex;
import fr.kawamind.domain.port.KnowledgeSourceRepository;
import fr.kawamind.domain.port.ProjectRepository;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** État de la connaissance d'un projet et recherche dans son index (FR-032, FR-043). */
public class KnowledgeQueries {

    public static final int MAX_QUERY = 2_000;
    public static final int MAX_HITS = 20;
    public static final int EXCERPT = 600;

    /** Compteurs, dernière synchronisation, connaissance partielle et état du modèle. */
    public record Status(long tickets, long docSections, long adrs, long architectureElements, Instant syncedAt,
            boolean partial, EmbeddingPort.State model, List<IndexableSource> sources) {
    }

    /** Résultat de la recherche d'essai, avec sa source, sa date et son niveau (016). */
    public record Hit(KnowledgeKind kind, String ref, String title, String status, ArchScope scope, String excerpt,
            String url, SourceOrigin origin, Instant updatedAt, Reliability level) {
    }

    private final ProjectRepository projects;
    private final KnowledgeIndex index;
    private final KnowledgeSourceRepository sources;
    private final EmbeddingPort embedding;
    private final Indexations indexations;
    private final JiraAccess jira;
    private final ProvenanceResolver provenance;

    public KnowledgeQueries(ProjectRepository projects, KnowledgeIndex index, KnowledgeSourceRepository sources,
            EmbeddingPort embedding, Indexations indexations, JiraAccess jira) {
        this(projects, index, sources, embedding, indexations, jira, ProvenanceResolver.defaults());
    }

    public KnowledgeQueries(ProjectRepository projects, KnowledgeIndex index, KnowledgeSourceRepository sources,
            EmbeddingPort embedding, Indexations indexations, JiraAccess jira, ProvenanceResolver provenance) {
        this.provenance = provenance;
        this.projects = projects;
        this.index = index;
        this.sources = sources;
        this.embedding = embedding;
        this.indexations = indexations;
        this.jira = jira;
    }

    public Status status(UUID projectId) {
        requireProject(projectId);
        KnowledgeSource source = sources.find(projectId);
        boolean incomplete = indexations.current(projectId)
                .map(s -> s.status() != Indexations.Status.SUCCEEDED
                        || s.errors().stream().anyMatch(e -> !e.warning())).orElse(false);
        EmbeddingPort.State model = embedding.state();
        return new Status(index.count(projectId, KnowledgeKind.TICKET), index.count(projectId, KnowledgeKind.DOC_SECTION),
                adrs(projectId), index.count(projectId, KnowledgeKind.ARCH_ELEMENT),
                source.syncedAt(), incomplete || model != EmbeddingPort.State.READY, model,
                indexations.sources(projectId));
    }

    /** ADR du projet, un ADR présent dans la documentation et dans les sources compté une fois (036). */
    private long adrs(UUID projectId) {
        long count = index.count(projectId, KnowledgeKind.ADR);
        return count == 0 ? 0 : count - fr.kawamind.domain.knowledge.AdrTwins.of(index.all(projectId, KnowledgeKind.ADR))
                .size();
    }

    /** Recherche hybride, ou par les termes seuls si le modèle n'est pas prêt (FR-043). */
    public List<Hit> search(UUID projectId, String query, Collection<KnowledgeKind> kinds) {
        requireProject(projectId);
        if (query == null || query.isBlank()) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Saisissez des mots à rechercher.");
        }
        if (query.length() > MAX_QUERY) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "La recherche dépasse 2 000 caractères.");
        }
        float[] vector = embedding.state() == EmbeddingPort.State.READY ? embedding.query(query) : null;
        ProvenanceResolver.Resolution resolution = provenance.forProject(projectId);
        return index.search(projectId, query, vector, vector == null ? null : embedding.modelId(), kinds, MAX_HITS)
                .stream().map(h -> hit(h.item(), resolution.of(h.item()))).toList();
    }

    private Hit hit(KnowledgeItem item, Provenance p) {
        String body = item.body();
        String excerpt = body.length() <= EXCERPT ? body : body.substring(0, EXCERPT - 1) + "…";
        return new Hit(item.kind(), item.ref(), item.title(), item.status(), item.scope(), excerpt, url(item),
                p.origin(), p.updatedAt(), p.level());
    }

    private String url(KnowledgeItem item) {
        return switch (item.kind()) {
            case TICKET -> jira.target().map(t -> t.issueUrl(item.ref())).orElse(null);
            case DOC_SECTION, ADR -> item.ref().toLowerCase(Locale.ROOT).startsWith("http") ? item.ref() : null;
            case ARCH_ELEMENT -> null;
        };
    }

    private void requireProject(UUID projectId) {
        if (projects.find(projectId).isEmpty()) {
            throw new DomainException(ErrorCode.PROJECT_NOT_FOUND);
        }
    }
}
