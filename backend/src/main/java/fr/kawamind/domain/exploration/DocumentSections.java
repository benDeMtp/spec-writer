package fr.kawamind.domain.exploration;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Sections d'un document envoyé à l'exploration (025, research.md R2) : coupé aux titres {@code #}
 * à {@code ###}, numérotées à partir de 0 en sautant les sections vides, avec le titre « Document —
 * Partie » : les mêmes numéros que l'index des dossiers de documents ({@code ref#n}).
 */
public final class DocumentSections {

    private static final Pattern HEADING_LINE = Pattern.compile("^#{1,3} (.+)$");

    /** Section numérotée et son texte, titre exclu. */
    public record Section(int n, String title, String body) {
    }

    private DocumentSections() {
    }

    public static List<Section> of(String title, String text) {
        List<String[]> parts = new ArrayList<>();
        String current = title;
        StringBuilder body = new StringBuilder();
        for (String line : (text == null ? "" : text).split("\n", -1)) {
            Matcher heading = HEADING_LINE.matcher(line);
            if (heading.matches()) {
                parts.add(new String[] {current, body.toString().strip()});
                current = heading.group(1).strip();
                body.setLength(0);
            } else {
                body.append(line).append('\n');
            }
        }
        parts.add(new String[] {current, body.toString().strip()});
        List<Section> sections = new ArrayList<>();
        int n = 0;
        for (String[] part : parts) {
            if (part[1].isBlank()) {
                continue;
            }
            String sectionTitle = part[0].equals(title) ? title : title + " — " + part[0];
            sections.add(new Section(n++, sectionTitle, part[1]));
        }
        return sections;
    }
}
