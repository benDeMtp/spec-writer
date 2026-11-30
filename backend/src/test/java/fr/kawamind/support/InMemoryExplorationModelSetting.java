package fr.kawamind.support;

import fr.kawamind.domain.port.ExplorationModelSetting;
import java.util.Optional;

/** Modèle d'exploration choisi, en mémoire (025). */
public class InMemoryExplorationModelSetting implements ExplorationModelSetting {

    public String chosen;

    @Override
    public Optional<String> chosen() {
        return Optional.ofNullable(chosen);
    }

    @Override
    public void choose(String modelId) {
        chosen = modelId;
    }
}
