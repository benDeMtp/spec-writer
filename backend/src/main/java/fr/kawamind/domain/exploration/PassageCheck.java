package fr.kawamind.domain.exploration;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Vérification des passages rendus par l'exploration (025, research.md R3, FR-005). Passage et
 * source sont comparés normalisés : NFC, blancs (espaces insécables compris) réduits à un espace,
 * guillemets et apostrophes typographiques ramenés à leur forme droite. Un passage trouvé dans la
 * section annoncée est gardé ; trouvé ailleurs, gardé avec l'ancre corrigée ; introuvable, écarté.
 * Le texte gardé est celui de la source.
 */
public final class PassageCheck {

    /** Passages gardés dans l'ordre du document, écartés et ancres corrigées. */
    public record Checked(List<Passage> kept, int discarded, int corrected) {
    }

    private PassageCheck() {
    }

    public static Checked verify(List<DocumentSections.Section> sections, List<RenderedPassage> rendered) {
        List<Normalized> bodies = sections.stream().map(s -> Normalized.of(s.body())).toList();
        List<Located> kept = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        int discarded = 0;
        int corrected = 0;
        for (RenderedPassage r : rendered) {
            String needle = Normalized.of(r.text()).text().strip();
            if (needle.isEmpty()) {
                continue;
            }
            int announced = indexOf(sections, r.section());
            Located found = announced >= 0 ? find(bodies, sections, announced, needle) : null;
            boolean moved = false;
            for (int i = 0; found == null && i < sections.size(); i++) {
                if (i != announced) {
                    found = find(bodies, sections, i, needle);
                    moved = found != null;
                }
            }
            if (found == null) {
                discarded++;
                continue;
            }
            if (!seen.add(found.index() + ":" + found.start())) {
                continue;
            }
            if (moved) {
                corrected++;
            }
            kept.add(found);
        }
        kept.sort(Comparator.comparingInt(Located::index).thenComparingInt(Located::start));
        return new Checked(kept.stream().map(Located::passage).toList(), discarded, corrected);
    }

    private static int indexOf(List<DocumentSections.Section> sections, int n) {
        for (int i = 0; i < sections.size(); i++) {
            if (sections.get(i).n() == n) {
                return i;
            }
        }
        return -1;
    }

    private static Located find(List<Normalized> bodies, List<DocumentSections.Section> sections, int i,
            String needle) {
        Normalized body = bodies.get(i);
        int at = body.text().indexOf(needle);
        if (at < 0) {
            return null;
        }
        DocumentSections.Section s = sections.get(i);
        String original = body.source().substring(body.origin()[at], body.origin()[at + needle.length() - 1] + 1);
        return new Located(i, at, new Passage(s.n(), s.title(), original));
    }

    private record Located(int index, int start, Passage passage) {
    }

    /** Texte normalisé, avec pour chaque caractère sa position dans la source (NFC). */
    record Normalized(String source, String text, int[] origin) {

        static Normalized of(String raw) {
            String source = Normalizer.normalize(raw == null ? "" : raw, Normalizer.Form.NFC);
            StringBuilder out = new StringBuilder(source.length());
            int[] origin = new int[source.length() + 1];
            boolean space = false;
            for (int i = 0; i < source.length(); i++) {
                char c = source.charAt(i);
                if (Character.isWhitespace(c) || Character.isSpaceChar(c)) {
                    if (!space && !out.isEmpty()) {
                        origin[out.length()] = i;
                        out.append(' ');
                    }
                    space = true;
                    continue;
                }
                space = false;
                origin[out.length()] = i;
                out.append(fold(c));
            }
            return new Normalized(source, out.toString(), origin);
        }

        private static char fold(char c) {
            return switch (c) {
                case '‘', '’', '‚', '′', '´' -> '\'';
                case '“', '”', '„', '«', '»', '″' -> '"';
                case '–', '—' -> '-';
                default -> c;
            };
        }
    }
}
