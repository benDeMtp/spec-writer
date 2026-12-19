package fr.kawamind.infrastructure.docs;

import fr.kawamind.domain.port.DocumentationReader.Section;
import java.util.List;

/**
 * Découpage d'un texte Markdown ou AsciiDoc en éléments à indexer, pour les lecteurs hors de ce
 * paquet (036 : ADR des racines de sources).
 */
public final class TextPages {

    private TextPages() {
    }

    /** Un ADR entier, avec son statut ; aucun élément pour une page d'index ou un modèle d'ADR. */
    public static List<Section> adr(String ref, String title, String text) {
        return AdrParser.indexOrTemplate(ref) ? List.of() : Sections.adr(ref, title, text);
    }
}
