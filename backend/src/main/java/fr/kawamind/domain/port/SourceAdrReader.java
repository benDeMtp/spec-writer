package fr.kawamind.domain.port;

import fr.kawamind.domain.port.DocumentationReader.Page;
import fr.kawamind.domain.sources.SourceRoot;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/**
 * ADR versionnés dans une racine de sources du projet (036, research.md R3) : fichiers Markdown et
 * AsciiDoc des dossiers {@code adr}, {@code adrs} et {@code decisions}, lus avec les mêmes filtres que
 * l'analyse de périmètre (013) : fichiers sensibles jamais lus, liens non suivis, {@code .gitignore}
 * et motifs d'exclusion respectés. Seuls ces fichiers sont lus ; rien d'autre de la racine.
 */
public interface SourceAdrReader {

    /** Préfixe des refs des ADR des sources ; la racine est désignée par son identifiant. */
    String PREFIX = fr.kawamind.domain.knowledge.AdrTwins.SOURCES_PREFIX;

    static String prefix(UUID rootId) {
        return PREFIX + rootId + "/";
    }

    static String ref(UUID rootId, String relativePath) {
        return prefix(rootId) + relativePath;
    }

    /** Fichier d'un dossier d'ADR qui n'a pas pu être lu. */
    record Skipped(String path, Reason reason) {
    }

    enum Reason { TOO_LARGE, BINARY, UNREADABLE }

    /**
     * Pages lues (sections de kind ADR, ref {@code src:<rootId>/<chemin>}), fichiers ignorés, et
     * problème de la racine qui a empêché de la parcourir ({@code null} sinon).
     */
    record Result(List<Page> pages, List<Skipped> skipped, SourceTree.RootProblem problem, boolean complete) {

        public Result {
            pages = List.copyOf(pages);
            skipped = List.copyOf(skipped);
        }

        public static Result of(SourceTree.RootProblem problem) {
            return new Result(List.of(), List.of(), problem, false);
        }
    }

    Result read(SourceRoot root, SourceTree.Limits limits, BooleanSupplier cancelled);
}
