package fr.kawamind.infrastructure.docs;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** 036 (research.md R1, R4) : reconnaissance d'un ADR par son nom, son titre et sa forme. */
class AdrParserTest {

    private static AdrParser.Page page(String ref, String title, List<String> headings, String text, List<String> menus) {
        return new AdrParser.Page(ref, title, headings, text, menus);
    }

    private static AdrParser.Page shaped(List<String> headings, String text) {
        return page("conception/choix-persistance.html", "Choix du mode de persistance", headings, text, List.of());
    }

    // ---------- T001 : règles de nom et de titre ----------

    @ParameterizedTest
    @ValueSource(strings = {"facturation/adr/adr-3.html", "adr/0002-notification.html", "decisions/0007-cache.docx",
            "docs/adr/0003-choix-du-cache.md", "doc/adr/0004-x.markdown", "adrs/0012-cache.adoc", "notes/adr-12.md"})
    void nomConventionnel(String ref) {
        assertThat(AdrParser.isAdr(page(ref, "Sans indice", List.of(), "", List.of()))).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"ADR-12 : cache des tickets", "Architecture Decision Record : cache Jira", "adr 7 Choix"})
    void titreConventionnel(String title) {
        assertThat(AdrParser.isAdr(page("pages/x.html", title, List.of(), "", List.of()))).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"adr/index.html", "docs/adr/README.md", "docs/adr/index.md", "decisions/sommaire.adoc",
            "docs/adr/template.md", "docs/adr/0000-template.md", "adr/0000-utiliser-des-adr.md"})
    void indexEtModelesJamaisAdr(String ref) {
        AdrParser.Page index = page(ref, "ADR-1 Liste des décisions", List.of("Contexte", "Décision", "Statut"),
                "Statut : Accepté", List.of("Architecture decision record"));
        assertThat(AdrParser.isAdr(index)).isFalse();
    }

    @Test
    void pageOrdinaireSansIndice() {
        assertThat(AdrParser.isAdr(page("regles/avoir.html", "Plafond d'un avoir", List.of("Règle", "Exemples"),
                "Un avoir ne dépasse pas la facture.", List.of()))).isFalse();
    }

    // ---------- T003 : la forme (FR-001, FR-002, FR-004) ----------

    @Test
    void decisionContexteEtStatut() {
        assertThat(AdrParser.isAdr(shaped(List.of("Contexte", "Décision", "Statut"), ""))).isTrue();
    }

    @Test
    void decisionConsequencesEtLigneDeStatut() {
        assertThat(AdrParser.isAdr(shaped(List.of("Décision", "Conséquences"), "Statut : Accepté\n\nOn garde SQLite.")))
                .isTrue();
    }

    @Test
    void variantesEtAnglais() {
        assertThat(AdrParser.isAdr(shaped(List.of("Context", "Décision retenue", "Consequences and risks"), ""))).isTrue();
        assertThat(AdrParser.isAdr(shaped(List.of("Contexte", "Decision"), "- Status: Proposed"))).isTrue();
        assertThat(AdrParser.isAdr(shaped(List.of("Statut de la décision", "Décision", "Conséquences"), ""))).isTrue();
    }

    @Test
    void decisionSeuleOuAvecUnSeulMarqueurHorsMenu() {
        assertThat(AdrParser.isAdr(shaped(List.of("Décision"), "La décision a été prise en comité."))).isFalse();
        assertThat(AdrParser.isAdr(shaped(List.of("Contexte", "Décision"), ""))).isFalse();
        assertThat(AdrParser.isAdr(shaped(List.of("Contexte", "Conséquences", "Statut"), "Une décision importante.")))
                .isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Architecture decision record", "ADR", "Décisions", "Décisions d'architecture"})
    void unSeulMarqueurSousUnMenuDAdr(String menu) {
        AdrParser.Page p = page("archi/choix-du-cache.html", "Choix du cache", List.of("Décision", "Statut"), "",
                List.of("Architecture", menu));
        assertThat(AdrParser.isAdr(p)).isTrue();
        assertThat(AdrParser.isAdr(page("archi/choix-du-cache.html", "Choix du cache", List.of("Décision"), "",
                List.of(menu)))).isFalse();
    }

    @Test
    void faqEtCompteRenduNeSontPasDesAdr() {
        assertThat(AdrParser.isAdr(shaped(List.of("Questions fréquentes", "Décisions", "Contacts"),
                "Qui prend la décision ? Le comité. Le statut des demandes est visible dans Jira."))).isFalse();
        assertThat(AdrParser.isAdr(shaped(List.of("Participants", "Ordre du jour", "Décisions prises"),
                "Contexte : la réunion du 3 mars."))).isFalse();
    }
}
