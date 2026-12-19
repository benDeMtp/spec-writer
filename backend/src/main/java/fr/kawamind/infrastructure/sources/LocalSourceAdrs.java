package fr.kawamind.infrastructure.sources;

import fr.kawamind.domain.port.DocumentationReader.Page;
import fr.kawamind.domain.port.SourceAdrReader;
import fr.kawamind.domain.port.SourceTree.Limits;
import fr.kawamind.domain.port.SourceTree.RootProblem;
import fr.kawamind.domain.sources.SourceRoot;
import fr.kawamind.infrastructure.docs.TextPages;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * ADR versionnés dans une racine de sources (036, research.md R3, R4). Le parcours est celui de
 * l'analyse de périmètre ({@link LocalSourceTree.Walk}) : dossiers générés ignorés, {@code .gitignore}
 * et motifs d'exclusion respectés, fichiers sensibles jamais lus, liens non suivis, limites de la 013.
 * Seuls les fichiers Markdown et AsciiDoc d'un dossier d'ADR sont lus.
 */
public final class LocalSourceAdrs implements SourceAdrReader {

    private static final Set<String> ADR_FOLDERS = Set.of("adr", "adrs", "decisions");
    private static final Pattern EXTENSION = Pattern.compile("\\.(?:md|markdown|adoc)$");
    private static final Pattern TITLE = Pattern.compile("(?m)^(?:#|=) +(.+?)\\s*$");

    @Override
    public Result read(SourceRoot root, Limits limits, BooleanSupplier cancelled) {
        RootProblem problem = LocalSourceTree.problem(java.nio.file.Path.of(root.location()));
        if (problem != null) {
            return Result.of(problem);
        }
        List<Page> pages = new ArrayList<>();
        List<Skipped> skipped = new ArrayList<>();
        LocalSourceTree.Walk walk = new LocalSourceTree.Walk(root, limits, cancelled, candidate -> {
            if (adrFile(candidate.path())) {
                read(root, candidate, limits, pages, skipped);
            }
        });
        walk.run();
        return new Result(pages, skipped, null, walk.stop == null && !walk.unreadable);
    }

    /** Fichier Markdown ou AsciiDoc dont un dossier parent est un dossier d'ADR. */
    static boolean adrFile(String relativePath) {
        String path = relativePath.toLowerCase(Locale.ROOT);
        if (!EXTENSION.matcher(path).find()) {
            return false;
        }
        String[] segments = path.split("/");
        for (int i = 0; i < segments.length - 1; i++) {
            if (ADR_FOLDERS.contains(segments[i])) {
                return true;
            }
        }
        return false;
    }

    private static void read(SourceRoot root, SourceSearch.Candidate candidate, Limits limits, List<Page> pages,
            List<Skipped> skipped) {
        if (candidate.size() > limits.maxFileBytes()) {
            skipped.add(new Skipped(candidate.path(), Reason.TOO_LARGE));
            return;
        }
        byte[] bytes;
        Instant modified;
        try (InputStream in = Files.newInputStream(candidate.file(), LinkOption.NOFOLLOW_LINKS)) {
            bytes = in.readNBytes((int) Math.min(limits.maxFileBytes() + 1, Integer.MAX_VALUE - 8));
            modified = Files.getLastModifiedTime(candidate.file(), LinkOption.NOFOLLOW_LINKS).toInstant();
        } catch (IOException e) {
            skipped.add(new Skipped(candidate.path(), Reason.UNREADABLE));
            return;
        }
        if (bytes.length > limits.maxFileBytes()) {
            skipped.add(new Skipped(candidate.path(), Reason.TOO_LARGE));
            return;
        }
        for (int i = 0; i < Math.min(bytes.length, SourceSearch.BINARY_PROBE); i++) {
            if (bytes[i] == 0) {
                skipped.add(new Skipped(candidate.path(), Reason.BINARY));
                return;
            }
        }
        String text = SourceSearch.decode(bytes).replace("\r\n", "\n");
        String ref = SourceAdrReader.ref(root.id(), candidate.path());
        String title = title(text, candidate.path());
        var sections = TextPages.adr(ref, title, text);
        if (!sections.isEmpty()) {
            pages.add(new Page(ref, title, text, sections, modified));
        }
    }

    /** Premier titre {@code #} ou {@code =} du fichier, sinon son nom sans extension. */
    static String title(String text, String path) {
        Matcher m = TITLE.matcher(text);
        if (m.find()) {
            return m.group(1);
        }
        String name = path.substring(path.lastIndexOf('/') + 1);
        return EXTENSION.matcher(name.toLowerCase(Locale.ROOT)).find() ? name.substring(0, name.lastIndexOf('.')) : name;
    }
}
