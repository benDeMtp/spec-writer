package fr.kawamind.domain.interview;

import fr.kawamind.domain.session.Language;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Passages du texte d'un ticket relu en séance (037, R6) : découpé par titres Markdown ({@code #} à
 * {@code ###}, le texte avant le premier titre formant un passage), à défaut par paragraphes. Au
 * plus {@value #MAX} passages, la fin regroupée dans le dernier.
 */
public final class TicketPassages {

    public static final int MAX = 99;
    public static final int MAX_TITLE = 80;
    private static final Pattern HEADING = Pattern.compile("^#{1,3}\\s+(.*)$");
    private static final Pattern KEY = Pattern.compile("P-\\d{2}");

    /** Un passage : sa clé ({@code P-01}), son rang, son titre (ou ses premiers mots), son texte. */
    public record Passage(String key, int number, String title, String text) {

        public String label(Language language) {
            return "Passage " + number + " — " + title;
        }
    }

    private TicketPassages() {
    }

    public static boolean isKey(String element) {
        return element != null && KEY.matcher(element).matches();
    }

    public static Optional<Passage> find(List<Passage> passages, String key) {
        return passages.stream().filter(p -> p.key().equals(key)).findFirst();
    }

    public static List<Passage> of(String markdown) {
        if (markdown == null || markdown.isBlank()) {
            return List.of();
        }
        String[] lines = markdown.replace("\r\n", "\n").split("\n", -1);
        boolean headed = false;
        for (String line : lines) {
            headed |= HEADING.matcher(line.strip()).matches();
        }
        List<String> blocks = headed ? byHeadings(lines) : byParagraphs(lines);
        if (blocks.size() > MAX) {
            List<String> kept = new ArrayList<>(blocks.subList(0, MAX - 1));
            kept.add(String.join("\n\n", blocks.subList(MAX - 1, blocks.size())));
            blocks = kept;
        }
        List<Passage> out = new ArrayList<>();
        for (String block : blocks) {
            int n = out.size() + 1;
            out.add(new Passage("P-%02d".formatted(n), n, title(block), block));
        }
        return List.copyOf(out);
    }

    private static List<String> byHeadings(String[] lines) {
        List<String> blocks = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String line : lines) {
            if (HEADING.matcher(line.strip()).matches()) {
                add(blocks, current);
                current.setLength(0);
            }
            current.append(line).append('\n');
        }
        add(blocks, current);
        return blocks;
    }

    private static List<String> byParagraphs(String[] lines) {
        List<String> blocks = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String line : lines) {
            if (line.isBlank()) {
                add(blocks, current);
                current.setLength(0);
            } else {
                current.append(line).append('\n');
            }
        }
        add(blocks, current);
        return blocks;
    }

    private static void add(List<String> blocks, StringBuilder block) {
        String text = block.toString().strip();
        if (!text.isEmpty()) {
            blocks.add(text);
        }
    }

    private static String title(String block) {
        String first = block.lines().findFirst().orElse("").strip();
        var heading = HEADING.matcher(first);
        String title = heading.matches() ? heading.group(1).strip() : block.replaceAll("\\s+", " ").strip();
        return title.length() <= MAX_TITLE ? title : title.substring(0, MAX_TITLE - 1).strip() + "…";
    }
}
