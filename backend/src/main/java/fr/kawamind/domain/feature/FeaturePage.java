package fr.kawamind.domain.feature;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Texte lu d'une page de feature, découpé en sections, avec sa version Confluence (029, R3, R8).
 * Partagé par les stories d'un même Epic ; relu quand la version change.
 */
public record FeaturePage(UUID projectId, String pageId, String title, int version, Instant updatedAt,
        List<Section> sections, Instant readAt, Instant verifiedAt) {

    /** Délai pendant lequel une vérification de version reste valable (R8). */
    public static final Duration FRESH = Duration.ofSeconds(60);
    /** Taille maximale du texte gardé (V40). */
    public static final int MAX_TEXT = 500_000;
    /** Marque d'un texte coupé faute de place, comme les documents (006). */
    public static final String TRUNCATED = "\n\n[document tronqué]";

    public FeaturePage {
        Objects.requireNonNull(projectId);
        new FeaturePageRef(pageId, title);
        if (version < 1) {
            throw new IllegalArgumentException("version");
        }
        sections = bounded(sections == null ? List.of() : sections);
        Objects.requireNonNull(readAt);
        Objects.requireNonNull(verifiedAt);
    }

    /** Vrai si la version n'a pas été vérifiée depuis {@link #FRESH}. */
    public boolean stale(Instant now) {
        return verifiedAt.plus(FRESH).isBefore(now);
    }

    public FeaturePage verified(Instant now) {
        return new FeaturePage(projectId, pageId, title, version, updatedAt, sections, readAt, now);
    }

    /** Texte entier : les sections dans l'ordre, chacune sous son titre. */
    public String fullText() {
        StringBuilder out = new StringBuilder();
        for (Section s : sections) {
            append(out, s);
        }
        return out.toString().strip();
    }

    /**
     * Sections dans l'ordre de la page jusqu'à {@code room} caractères ; au-delà, le texte est coupé à
     * une section et marqué {@link #TRUNCATED} (FR-015, R6).
     */
    public Cut text(int room) {
        StringBuilder out = new StringBuilder();
        for (Section s : sections) {
            StringBuilder next = new StringBuilder(out);
            append(next, s);
            if (next.length() > room) {
                if (out.isEmpty()) {
                    // une première section trop longue est coupée elle-même, pour ne pas tout perdre
                    int keep = Math.max(0, room - TRUNCATED.length());
                    return new Cut(next.substring(0, Math.min(keep, next.length())).stripTrailing() + TRUNCATED, true);
                }
                return new Cut(out.toString().strip() + TRUNCATED, true);
            }
            out = next;
        }
        return new Cut(out.toString().strip(), false);
    }

    private static void append(StringBuilder out, Section s) {
        if (!out.isEmpty()) {
            out.append("\n\n");
        }
        if (s.title() != null && !s.title().isBlank()) {
            out.append("## ").append(s.title().strip()).append("\n\n");
        }
        out.append(s.text().strip());
    }

    private static List<Section> bounded(List<Section> sections) {
        List<Section> kept = new ArrayList<>();
        int total = 0;
        for (Section s : sections) {
            int size = s.text().length() + (s.title() == null ? 0 : s.title().length());
            if (total + size > MAX_TEXT) {
                break;
            }
            total += size;
            kept.add(s);
        }
        return List.copyOf(kept);
    }

    /** Section de la page : ancre Confluence (h2), titre, texte. */
    public record Section(String anchor, String title, String text) {
        public Section {
            text = text == null ? "" : text;
        }
    }

    /** Texte transmis et indicateur « coupée ». */
    public record Cut(String text, boolean truncated) {
    }
}
