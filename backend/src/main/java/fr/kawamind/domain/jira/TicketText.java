package fr.kawamind.domain.jira;

import java.util.stream.Collectors;

/**
 * Texte d'un ticket comparé par la surveillance (035, research R1) : le titre en tête, puis la
 * description convertie en Markdown ; espaces de fin de ligne retirés, coupé à {@link #MAX_LENGTH}.
 */
public final class TicketText {

    public static final int MAX_LENGTH = 100_000;

    private TicketText() {
    }

    public static String of(String summary, String markdown) {
        String title = summary == null ? "" : summary.strip();
        String body = markdown == null ? "" : markdown;
        String raw = body.isBlank() ? "# " + title : "# " + title + "\n\n" + body;
        String text = raw.replace("\r\n", "\n").lines().map(String::stripTrailing)
                .collect(Collectors.joining("\n")).strip();
        return text.length() > MAX_LENGTH ? text.substring(0, MAX_LENGTH) : text;
    }
}
