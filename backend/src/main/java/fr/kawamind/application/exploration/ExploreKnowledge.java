package fr.kawamind.application.exploration;

import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.exploration.Demand;
import fr.kawamind.domain.exploration.DocumentSections;
import fr.kawamind.domain.exploration.Exploration;
import fr.kawamind.domain.exploration.ExplorationRequest;
import fr.kawamind.domain.exploration.Passage;
import fr.kawamind.domain.exploration.PassageCheck;
import fr.kawamind.domain.exploration.RenderedPassage;
import fr.kawamind.domain.knowledge.ProjectKnowledge;
import fr.kawamind.domain.port.ClockPort;
import fr.kawamind.domain.port.ExplorationCache;
import fr.kawamind.domain.port.ExplorationLlm;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.jboss.logging.Logger;

/**
 * Exploration des documents coupés ou sans place (025, research.md R1 à R5, R8). Chaque document
 * est pris dans le cache s'il y est, sinon lu en entier par le modèle d'exploration, en morceaux de
 * sections entières si la fenêtre l'exige, plusieurs documents en même temps. Les passages rendus
 * sont vérifiés contre la source ({@link PassageCheck}) et plafonnés à la part du document. Un échec
 * laisse le document coupé comme avant ; il n'est pas gardé. Le journal ne garde que la référence,
 * le modèle, des nombres et le motif.
 */
public class ExploreKnowledge {

    private static final Logger LOG = Logger.getLogger(ExploreKnowledge.class);
    /** Délai global des explorations d'une opération. */
    static final long TIMEOUT_SECONDS = 600;

    private final ExplorationLlm llm;
    private final ExplorationCache cache;
    private final ExplorationModel model;
    private final ClockPort clock;
    private final String fingerprint;
    private final int parallelism;

    public ExploreKnowledge(ExplorationLlm llm, ExplorationCache cache, ExplorationModel model, ClockPort clock,
            String fingerprint, int parallelism) {
        this.llm = llm;
        this.cache = cache;
        this.model = model;
        this.clock = clock;
        this.fingerprint = fingerprint;
        this.parallelism = Math.max(1, parallelism);
    }

    /** La connaissance, ses documents à explorer remplacés par leurs passages. */
    public ProjectKnowledge apply(UUID projectId, ProjectKnowledge knowledge, Demand demand) {
        if (knowledge.toExplore().isEmpty()) {
            return knowledge;
        }
        ExplorationModel.Resolved resolved = model.resolve();
        List<ExplorationRequest> requests = knowledge.toExplore();
        List<Exploration> done = new ArrayList<>();
        Semaphore slots = new Semaphore(parallelism);
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<Exploration>> futures = new ArrayList<>();
            for (ExplorationRequest r : requests) {
                futures.add(pool.submit(() -> {
                    slots.acquire();
                    try {
                        return exploreOne(projectId, r, demand, resolved);
                    } finally {
                        slots.release();
                    }
                }));
            }
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(TIMEOUT_SECONDS);
            for (int i = 0; i < requests.size(); i++) {
                done.add(await(futures.get(i), requests.get(i), resolved, deadline));
            }
            futures.forEach(f -> f.cancel(true));
        }
        return knowledge.withExplorations(done);
    }

    /** Un document, pour l'agent de la conversation (US2) : même cache, même vérification. */
    public Exploration exploreOne(UUID projectId, ExplorationRequest request, Demand demand) {
        return exploreOne(projectId, request, demand, model.resolve());
    }

    private Exploration exploreOne(UUID projectId, ExplorationRequest r, Demand demand,
            ExplorationModel.Resolved resolved) {
        String modelKey = resolved.modelId() == null ? "generation" : resolved.modelId();
        ExplorationCache.Key key = new ExplorationCache.Key(projectId, r.ref(), r.contentHash(), demand.hash(),
                modelKey, fingerprint);
        Optional<ExplorationCache.Kept> kept = cache.find(key);
        if (kept.isPresent()) {
            LOG.infof("Exploration : %s réutilisée (%d passages)", r.ref(), kept.get().exploration().passages().size());
            return kept.get().exploration().withRef(r.ref(), r.title()).capToPart(r.part())
                    .reusedFrom(kept.get().at()).withFallback(resolved.fallback());
        }
        try {
            Exploration fresh = read(r, demand, resolved);
            cache.save(key, fresh, clock.now());
            Exploration out = fresh.capToPart(r.part()).withFallback(resolved.fallback());
            LOG.infof("Exploration : %s lue par %s, %d passages, %d écartés, %d ancres corrigées, %d en surplus",
                    r.ref(), modelKey, out.passages().size(), out.discarded(), out.corrected(), out.overflow());
            return out;
        } catch (DomainException e) {
            LOG.warnf("Exploration : %s impossible (%s)", r.ref(), e.code());
            return Exploration.failed(r.ref(), r.title(), resolved.modelId(), failure(e.code()))
                    .withFallback(resolved.fallback());
        }
    }

    /** Lecture du document entier, en morceaux de sections entières dans la fenêtre du modèle. */
    private Exploration read(ExplorationRequest r, Demand demand, ExplorationModel.Resolved resolved) {
        List<List<DocumentSections.Section>> pieces = pieces(DocumentSections.of(r.title(), r.text()),
                resolved.window());
        List<Passage> passages = new ArrayList<>();
        int discarded = 0;
        int corrected = 0;
        for (int i = 0; i < pieces.size(); i++) {
            List<DocumentSections.Section> piece = pieces.get(i);
            ExplorationLlm.Rendered rendered = llm.explore(new ExplorationLlm.Prompt(demand.text(), r.ref(), r.title(),
                    i + 1, pieces.size(), piece), resolved.modelId());
            List<RenderedPassage> given = rendered.passages() == null ? List.of() : rendered.passages();
            PassageCheck.Checked checked = PassageCheck.verify(piece, given);
            passages.addAll(checked.kept());
            discarded += checked.discarded();
            corrected += checked.corrected();
        }
        return Exploration.of(r.ref(), r.title(), resolved.modelId(), passages, discarded, corrected);
    }

    /**
     * Morceaux de sections entières de {@code window} caractères au plus ; une section plus longue
     * est coupée à ses paragraphes (même numéro), puis net s'il le faut.
     */
    static List<List<DocumentSections.Section>> pieces(List<DocumentSections.Section> sections, int window) {
        List<List<DocumentSections.Section>> out = new ArrayList<>();
        List<DocumentSections.Section> current = new ArrayList<>();
        int size = 0;
        for (DocumentSections.Section s : sections) {
            for (DocumentSections.Section part : split(s, window)) {
                if (size + part.body().length() > window && !current.isEmpty()) {
                    out.add(current);
                    current = new ArrayList<>();
                    size = 0;
                }
                current.add(part);
                size += part.body().length();
            }
        }
        if (!current.isEmpty()) {
            out.add(current);
        }
        return out;
    }

    private static List<DocumentSections.Section> split(DocumentSections.Section s, int window) {
        if (s.body().length() <= window) {
            return List.of(s);
        }
        List<DocumentSections.Section> parts = new ArrayList<>();
        String rest = s.body();
        while (rest.length() > window) {
            int cut = rest.lastIndexOf("\n\n", window);
            cut = cut > 0 ? cut : window;
            parts.add(new DocumentSections.Section(s.n(), s.title(), rest.substring(0, cut).strip()));
            rest = rest.substring(cut).strip();
        }
        if (!rest.isBlank()) {
            parts.add(new DocumentSections.Section(s.n(), s.title(), rest));
        }
        return parts;
    }

    private Exploration await(Future<Exploration> f, ExplorationRequest r, ExplorationModel.Resolved resolved,
            long deadline) {
        try {
            return f.get(Math.max(0, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
        } catch (TimeoutException e) {
            f.cancel(true);
            LOG.warnf("Exploration : %s abandonnée, délai dépassé", r.ref());
            return Exploration.failed(r.ref(), r.title(), resolved.modelId(), "le délai est dépassé")
                    .withFallback(resolved.fallback());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Exploration.failed(r.ref(), r.title(), resolved.modelId(), "l'opération a été interrompue")
                    .withFallback(resolved.fallback());
        } catch (ExecutionException e) {
            LOG.warnf("Exploration : %s impossible (%s)", r.ref(), e.getCause().getClass().getSimpleName());
            return Exploration.failed(r.ref(), r.title(), resolved.modelId(), "une erreur inattendue est survenue")
                    .withFallback(resolved.fallback());
        }
    }

    /** Motif d'un échec, en vocabulaire métier. */
    static String failure(ErrorCode code) {
        return switch (code) {
            case LLM_UNAVAILABLE -> "le modèle d'exploration n'a pas répondu";
            case LLM_INVALID_OUTPUT -> "la réponse du modèle d'exploration était inutilisable";
            case MODEL_UNAVAILABLE -> "le modèle d'exploration n'est pas disponible pour votre compte";
            case QUOTA_EXHAUSTED -> "le quota GitHub Copilot est épuisé";
            case COPILOT_NOT_CONNECTED -> "GitHub Copilot n'est pas connecté";
            default -> "l'exploration a échoué";
        };
    }
}
