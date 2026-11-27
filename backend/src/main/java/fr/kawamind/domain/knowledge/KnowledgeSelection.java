package fr.kawamind.domain.knowledge;

import fr.kawamind.domain.knowledge.ArchitectureModel.DeploymentFact;
import fr.kawamind.domain.knowledge.ArchitectureModel.Exchange;
import java.util.List;

/**
 * Connaissance transmise à l'IA pour une session, enregistrée avec la version (data-model.md,
 * KnowledgeSelection ; research.md R24) : empreinte de la fiche générale, éléments retenus et faits
 * d'architecture calculés.
 */
public record KnowledgeSelection(String generalSheetHash, List<Selected> items, List<ImpactedModule> modules,
        List<Exchange> exchanges, List<DeploymentFact> deploymentFacts, List<ExploredDocument> explorations) {

    public static final KnowledgeSelection EMPTY = new KnowledgeSelection(null, List.of(), List.of(), List.of(),
            List.of());

    /**
     * Document lu par extraction ciblée (025, data-model) : modèle, repli, issue, nombre de passages
     * transmis, écartés et en surplus, réutilisation du cache, motif d'un échec. Sans contenu.
     */
    public record ExploredDocument(String ref, String title, String model, String fallback, String outcome,
            int passages, int discarded, int overflow, boolean reused, java.time.Instant reusedAt, String failure) {
    }

    public KnowledgeSelection(String generalSheetHash, List<Selected> items, List<ImpactedModule> modules,
            List<Exchange> exchanges, List<DeploymentFact> deploymentFacts) {
        this(generalSheetHash, items, modules, exchanges, deploymentFacts, List.of());
    }

    public record Selected(KnowledgeKind kind, String ref, int chunk, String contentHash) {

        public static Selected of(KnowledgeItem item) {
            return new Selected(item.kind(), item.ref(), item.chunk(), item.contentHash());
        }
    }

    public record ImpactedModule(String name, ArchScope scope) {
    }

    public KnowledgeSelection {
        items = items == null ? List.of() : List.copyOf(items);
        modules = modules == null ? List.of() : List.copyOf(modules);
        exchanges = exchanges == null ? List.of() : List.copyOf(exchanges);
        deploymentFacts = deploymentFacts == null ? List.of() : List.copyOf(deploymentFacts);
        explorations = explorations == null ? List.of() : List.copyOf(explorations);
    }
}
