package fr.kawamind.domain.port;

import java.util.Optional;

/** Modèle d'exploration choisi (025, research.md R11) ; vide : le modèle de la génération. */
public interface ExplorationModelSetting {

    Optional<String> chosen();

    void choose(String modelId);
}
