package fr.kawamind.domain.port;

import fr.kawamind.domain.exploration.DocumentSections;
import fr.kawamind.domain.exploration.RenderedPassage;
import java.util.List;

/**
 * Opération {@code explore-document} (025, contracts/llm-exploration.md) : un morceau de document,
 * en sections numérotées, lu pour une demande, avec le modèle donné ({@code null} : le modèle de la
 * génération). Le texte rendu n'est jamais transmis tel quel : il est vérifié contre la source.
 */
public interface ExplorationLlm {

    record Prompt(String demand, String ref, String title, int piece, int pieces,
            List<DocumentSections.Section> sections) {
    }

    record Rendered(List<RenderedPassage> passages, boolean nothingRelevant) {
    }

    Rendered explore(Prompt prompt, String modelId);
}
