package fr.kawamind.infrastructure.docs;

import fr.kawamind.domain.knowledge.AdrStatus;
import java.text.Normalizer;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reconnaît une page d'ADR et lit son statut (research.md R20 ; 036, R1 et R4). Une page est un ADR
 * si son titre cite {@code ADR-<n>} ou « Architecture Decision Record », si son fichier s'appelle
 * {@code adr-<n>} ou s'il est numéroté dans un dossier {@code adr}, {@code adrs} ou {@code decisions}
 * (convention adr-tools), ou si elle est construite comme un ADR : une rubrique Décision et au moins
 * deux marqueurs parmi Contexte, Conséquences et Statut, un seul sous un menu d'ADR. Une page d'index,
 * de sommaire ou un modèle d'ADR n'en est jamais un. La ligne de statut peut être un élément de liste.
 */
final class AdrParser {

    private static final Pattern TITLE = Pattern.compile("\\badr[-_ ]?\\d+\\b|architecture decision record");
    private static final String EXTENSIONS = "(?:html?|docx|pdf|md|markdown|adoc)";
    private static final Pattern FILE = Pattern.compile("(^|/)adr[-_]?\\d+[^/]*\\." + EXTENSIONS + "$");
    /**
     * Convention adr-tools / Log4brains : {@code adr/0002-titre.html}, dans un dossier de décisions ;
     * aussi en Word ou en PDF dans un dossier de documents (006).
     */
    private static final Pattern NUMBERED = Pattern.compile("(^|/)(adr|adrs|decisions)/\\d+[-_][^/]*\\." + EXTENSIONS + "$");
    /** Page d'index, de sommaire ou modèle d'ADR (036, FR-005). */
    private static final Pattern NOT_AN_ADR = Pattern
            .compile("^(?:index|readme|sommaire|summary|toc|template|modele|0+(?:[-_].*)?)$");
    /** Menu qui range des ADR (036, R2). */
    private static final Pattern ADR_MENU = Pattern
            .compile("\\badrs?\\b|architecture decision record|\\bdecisions\\b");
    private static final Pattern STATUS_LINE = Pattern.compile("(?m)^\\s*(?:[-*•]\\s*)?(?:statut|status)\\s*:\\s*(.+)$");
    private static final Pattern STATUS_TITLE = Pattern.compile("^(?:statut|status)$");

    private AdrParser() {
    }

    /**
     * Ce qu'on sait d'une page pour dire si c'est un ADR.
     *
     * @param headings titres de ses rubriques
     * @param menus    libellés des menus qui la contiennent (Antora), du plus haut au plus proche
     */
    record Page(String ref, String title, Collection<String> headings, String text, List<String> menus) {
    }

    static boolean isAdr(String ref, String title) {
        return isAdr(new Page(ref, title, List.of(), "", List.of()));
    }

    static boolean isAdr(Page page) {
        String path = page.ref() == null ? "" : page.ref().toLowerCase(Locale.ROOT).replaceAll("[?#].*$", "");
        if (indexOrTemplate(path)) {
            return false;
        }
        return FILE.matcher(path).find() || NUMBERED.matcher(path).find()
                || page.title() != null && TITLE.matcher(fold(page.title())).find() || shaped(page);
    }

    /** Page d'index, de sommaire ou modèle d'ADR, d'après le nom de son fichier (FR-005). */
    static boolean indexOrTemplate(String ref) {
        String path = ref == null ? "" : ref.toLowerCase(Locale.ROOT).replaceAll("[?#].*$", "");
        String name = path.substring(path.lastIndexOf('/') + 1).replaceFirst("\\.[^.]*$", "");
        return NOT_AN_ADR.matcher(name).matches();
    }

    /** Une rubrique Décision et assez de marqueurs (036, FR-001, FR-002). */
    private static boolean shaped(Page page) {
        boolean decision = false;
        boolean context = false;
        boolean consequences = false;
        boolean status = STATUS_LINE.matcher(fold(page.text() == null ? "" : page.text())).find();
        for (String heading : page.headings() == null ? List.<String>of() : page.headings()) {
            String h = fold(heading).strip();
            decision |= h.startsWith("decision");
            context |= h.startsWith("contexte") || h.startsWith("context");
            consequences |= h.startsWith("consequence");
            status |= h.startsWith("statut") || h.startsWith("status");
        }
        int markers = (context ? 1 : 0) + (consequences ? 1 : 0) + (status ? 1 : 0);
        return decision && markers >= (menuOfAdrs(page.menus()) ? 1 : 2);
    }

    static boolean menuOfAdrs(List<String> menus) {
        return menus != null && menus.stream().anyMatch(m -> ADR_MENU.matcher(fold(m)).find());
    }

    /**
     * Statut lu dans une ligne « Statut : … » ou « Status: … », sinon dans la première ligne de la
     * section intitulée « Statut » ou « Status ».
     *
     * @param text      texte structuré de la page
     * @param sections  titre et texte de chaque section, dans l'ordre
     */
    static AdrStatus.Statement statement(String text, Map<String, String> sections) {
        Matcher line = STATUS_LINE.matcher(fold(text == null ? "" : text));
        if (line.find()) {
            return AdrStatus.parse(line.group(1));
        }
        for (Map.Entry<String, String> section : sections.entrySet()) {
            if (STATUS_TITLE.matcher(fold(section.getKey()).strip()).matches()) {
                String first = section.getValue().strip().lines().findFirst().orElse("");
                return AdrStatus.parse(first);
            }
        }
        return AdrStatus.Statement.UNKNOWN;
    }

    private static String fold(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }
}
