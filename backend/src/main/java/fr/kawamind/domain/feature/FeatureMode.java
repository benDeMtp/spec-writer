package fr.kawamind.domain.feature;

/** Qui décide de la feature d'une story (029, R4) : l'outil, l'utilisateur par un choix, ou personne. */
public enum FeatureMode {
    AUTO,
    CHOSEN,
    EXCLUDED
}
