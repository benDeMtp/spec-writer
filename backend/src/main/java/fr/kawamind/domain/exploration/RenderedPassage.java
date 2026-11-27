package fr.kawamind.domain.exploration;

/** Passage tel que le modèle d'exploration le rend : le numéro de section annoncé et son texte. */
public record RenderedPassage(int section, String text) {

    public RenderedPassage {
        text = text == null ? "" : text;
    }
}
