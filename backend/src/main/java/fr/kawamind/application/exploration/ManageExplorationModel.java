package fr.kawamind.application.exploration;

import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.exploration.Qualification;
import fr.kawamind.domain.port.ExplorationModelSetting;
import fr.kawamind.domain.settings.ModelCapacity;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Réglage du modèle d'exploration (025, US3, research.md R11) : état de chaque modèle disponible sur
 * le compte (qualifié, pas assez fiable, à requalifier, non qualifié), coût d'une qualification
 * locale, et choix limité aux modèles qualifiés.
 */
public class ManageExplorationModel {

    /** Un modèle disponible et sa qualification. */
    public record ModelState(String id, String name, String verdict, String origin, Double recall, String date,
            int requests) {
    }

    /** Le réglage : modèle choisi, modèle utilisé, motif du repli, empreinte, modèles. */
    public record View(String chosen, String effective, String fallback, String fingerprint, List<ModelState> models) {
    }

    private final ExplorationModel model;
    private final ExplorationModelSetting setting;
    private final Supplier<List<String>> available;
    private final Supplier<List<ModelCapacity>> capacities;
    private final Supplier<List<QualificationScoring.Case>> localCorpus;

    public ManageExplorationModel(ExplorationModel model, ExplorationModelSetting setting,
            Supplier<List<String>> available, Supplier<List<ModelCapacity>> capacities,
            Supplier<List<QualificationScoring.Case>> localCorpus) {
        this.model = model;
        this.setting = setting;
        this.available = available;
        this.capacities = capacities;
        this.localCorpus = localCorpus;
    }

    public View view() {
        ExplorationModel.Resolved resolved = model.resolve();
        List<ModelState> models = available.get().stream().filter(id -> !"auto".equals(id)).map(this::state).toList();
        return new View(setting.chosen().orElse(null), resolved.modelId(), resolved.fallback(), model.fingerprint(),
                models);
    }

    /** Choisit un modèle qualifié et disponible ; {@code null} : le modèle de la génération. */
    public View choose(String modelId) {
        if (modelId == null || modelId.isBlank()) {
            setting.choose(null);
            return view();
        }
        if (!available.get().contains(modelId)) {
            throw new DomainException(ErrorCode.MODEL_UNAVAILABLE);
        }
        if (model.verdict(modelId) != Qualification.Verdict.QUALIFIED) {
            throw new DomainException(ErrorCode.MODEL_NOT_QUALIFIED);
        }
        setting.choose(modelId);
        return view();
    }

    /** Requêtes d'une qualification locale de ce modèle (R14). */
    public int requests(String modelId) {
        ExplorationModel.Resolved r = new ExplorationModel.Resolved(modelId, model.promptTokens(modelId), null);
        return QualificationScoring.requests(localCorpus.get(), r.window());
    }

    private ModelState state(String id) {
        String name = capacities.get().stream().filter(c -> c.id().equals(id)).findFirst().map(ModelCapacity::name)
                .orElse(id);
        Optional<Qualification> q = model.best(id);
        String verdict = q.map(x -> x.verdict(model.fingerprint()).name()).orElse("NONE");
        return new ModelState(id, name, verdict, q.map(x -> x.origin().name()).orElse(null),
                q.map(Qualification::recall).orElse(null), q.map(x -> x.date().toString()).orElse(null), requests(id));
    }
}
