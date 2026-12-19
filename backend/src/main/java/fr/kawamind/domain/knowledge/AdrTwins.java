package fr.kawamind.domain.knowledge;

import java.text.Normalizer;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Un même ADR présent dans la documentation et dans les sources du code (036, research.md R7) : même
 * titre normalisé (accents, casse, ponctuation et numéro en tête retirés) et même numéro, ou numéro
 * absent d'un côté. Deux ADR de même origine ne sont jamais réunis ; deux ADR de même numéro et de
 * titres différents restent deux. La documentation est gardée, le fichier des sources devient un
 * autre emplacement.
 */
public final class AdrTwins {

    /** Préfixe des références des ADR lus dans une racine de sources. */
    public static final String SOURCES_PREFIX = "src:";

    private static final Pattern LEADING_NUMBER = Pattern.compile(
            "^\\s*(?:adr[-_ ]?0*\\d+|0*\\d+\\.?)\\s*[:.\\-–—]?\\s*", Pattern.CASE_INSENSITIVE);
    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern NOT_ALNUM = Pattern.compile("[^\\p{L}\\p{N}]+");

    private AdrTwins() {
    }

    public static boolean fromSources(String ref) {
        return ref != null && ref.startsWith(SOURCES_PREFIX);
    }

    /**
     * Jumeaux parmi les ADR donnés (seul le morceau 0 de chacun compte) : référence de l'ADR des
     * sources vers celle de l'ADR de la documentation qu'il double. Un ADR de la documentation n'a
     * qu'un jumeau.
     */
    public static Map<String, String> of(Collection<KnowledgeItem> adrs) {
        List<KnowledgeItem> heads = adrs.stream().filter(a -> a.chunk() == 0).toList();
        List<KnowledgeItem> docs = heads.stream().filter(a -> !fromSources(a.ref())).toList();
        Map<String, String> out = new LinkedHashMap<>();
        if (docs.isEmpty()) {
            return out;
        }
        Set<String> taken = new HashSet<>();
        for (KnowledgeItem source : heads) {
            if (!fromSources(source.ref())) {
                continue;
            }
            String title = normalized(source.title());
            OptionalInt number = AdrNumber.of(source.ref(), source.title());
            for (KnowledgeItem doc : docs) {
                if (!taken.contains(doc.ref()) && title.equals(normalized(doc.title()))
                        && compatible(number, AdrNumber.of(doc.ref(), doc.title()))) {
                    taken.add(doc.ref());
                    out.put(source.ref(), doc.ref());
                    break;
                }
            }
        }
        return out;
    }

    private static boolean compatible(OptionalInt a, OptionalInt b) {
        return a.isEmpty() || b.isEmpty() || a.getAsInt() == b.getAsInt();
    }

    /** Titre replié : sans numéro en tête, sans accents ni ponctuation, en minuscules. */
    static String normalized(String title) {
        if (title == null) {
            return "";
        }
        String bare = LEADING_NUMBER.matcher(title).replaceFirst("");
        String folded = MARKS.matcher(Normalizer.normalize(bare, Normalizer.Form.NFD)).replaceAll("");
        return NOT_ALNUM.matcher(folded.toLowerCase(Locale.ROOT)).replaceAll(" ").strip();
    }
}
