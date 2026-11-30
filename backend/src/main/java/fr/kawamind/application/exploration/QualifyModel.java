package fr.kawamind.application.exploration;

import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.exploration.Qualification;
import fr.kawamind.domain.port.ClockPort;
import fr.kawamind.domain.port.ExplorationLlm;
import fr.kawamind.domain.port.QualificationStore;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.jboss.logging.Logger;

/**
 * Qualification locale d'un modèle pour l'exploration (025, US5, research.md R14) : sur le corpus
 * synthétique embarqué, après annonce du nombre de requêtes et confirmation ; une à la fois, cas
 * après cas, progression lisible. Le résultat n'est gardé que si tous les cas ont abouti.
 */
public class QualifyModel {

    private static final Logger LOG = Logger.getLogger(QualifyModel.class);

    /** Avancement de la qualification en cours ou de la dernière. */
    public record Progress(String model, int requests, int done, State state, Qualification result, String reason) {
    }

    public enum State {
        RUNNING, DONE, FAILED
    }

    private final ExplorationLlm llm;
    private final QualificationStore store;
    private final ManageExplorationModel manage;
    private final ExplorationModel model;
    private final Supplier<List<String>> available;
    private final Supplier<List<QualificationScoring.Case>> corpus;
    private final ClockPort clock;
    private final Executor executor;
    private final AtomicReference<Progress> current = new AtomicReference<>();

    public QualifyModel(ExplorationLlm llm, QualificationStore store, ManageExplorationModel manage,
            ExplorationModel model, Supplier<List<String>> available, Supplier<List<QualificationScoring.Case>> corpus,
            ClockPort clock, Executor executor) {
        this.llm = llm;
        this.store = store;
        this.manage = manage;
        this.model = model;
        this.available = available;
        this.corpus = corpus;
        this.clock = clock;
        this.executor = executor;
    }

    /** Lance la qualification de {@code modelId} ; sans confirmation, refusée avec le nombre de requêtes. */
    public synchronized Progress start(String modelId, boolean confirmed) {
        if (modelId == null || !available.get().contains(modelId)) {
            throw new DomainException(ErrorCode.MODEL_UNAVAILABLE);
        }
        int requests = manage.requests(modelId);
        if (!confirmed) {
            throw new DomainException(ErrorCode.CONFIRMATION_REQUIRED,
                    "Confirmez les " + requests + " requêtes avant de lancer la qualification.");
        }
        Progress running = current.get();
        if (running != null && running.state() == State.RUNNING) {
            throw new DomainException(ErrorCode.QUALIFICATION_RUNNING);
        }
        Progress started = new Progress(modelId, requests, 0, State.RUNNING, null, null);
        current.set(started);
        executor.execute(() -> run(modelId, requests));
        return started;
    }

    /** La qualification en cours ou la dernière, s'il y en a une depuis le démarrage. */
    public java.util.Optional<Progress> current() {
        return java.util.Optional.ofNullable(current.get());
    }

    private void run(String modelId, int requests) {
        List<QualificationScoring.Case> cases = corpus.get();
        int window = new ExplorationModel.Resolved(modelId, model.promptTokens(modelId), null).window();
        List<QualificationScoring.Scored> scored = new ArrayList<>();
        try {
            int done = 0;
            for (QualificationScoring.Case c : cases) {
                scored.add(QualificationScoring.score(llm, modelId, window, c));
                done += ExploreKnowledge.pieces(fr.kawamind.domain.exploration.DocumentSections.of(c.title(),
                        c.document()), window).size();
                current.set(new Progress(modelId, requests, done, State.RUNNING, null, null));
            }
            Qualification q = QualificationScoring.qualification(modelId, scored, clock.now(), model.fingerprint(),
                    Qualification.Origin.LOCAL);
            store.saveLocal(q);
            LOG.infof("Qualification de %s : rappel %.2f, fidélité %.2f, %s", modelId, q.recall(), q.fidelity(),
                    q.verdict(model.fingerprint()));
            current.set(new Progress(modelId, requests, requests, State.DONE, q, null));
        } catch (DomainException e) {
            LOG.warnf("Qualification de %s interrompue (%s)", modelId, e.code());
            current.set(new Progress(modelId, requests, scored.size(), State.FAILED, null,
                    ExploreKnowledge.failure(e.code())));
        } catch (RuntimeException e) {
            LOG.warnf("Qualification de %s interrompue (%s)", modelId, e.getClass().getSimpleName());
            current.set(new Progress(modelId, requests, scored.size(), State.FAILED, null,
                    "une erreur inattendue est survenue"));
        }
    }
}
