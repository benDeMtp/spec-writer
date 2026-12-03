package fr.kawamind.domain.feature;

/** Résultat de la dernière résolution (029, data-model.md) ; seuls FOUND et CHOSEN sont transmis. */
public enum FeatureState {
    FOUND,
    CHOSEN,
    EXCLUDED,
    AMBIGUOUS,
    NONE,
    UNREADABLE;

    public boolean transmissible() {
        return this == FOUND || this == CHOSEN;
    }
}
