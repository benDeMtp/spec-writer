package fr.kawamind.infrastructure.docs;

import static org.assertj.core.api.Assertions.assertThat;

import fr.kawamind.domain.knowledge.AdrStatus;
import fr.kawamind.domain.knowledge.KnowledgeKind;
import fr.kawamind.domain.port.DocumentationReader.Section;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 036 (T007) : forme d'un ADR dans un texte découpé par ses titres, Markdown ou AsciiDoc. */
class SectionsTest {

    @Test
    void adrMarkdownConstruitCommeTel() {
        String text = """
                # Choix du mode de persistance

                ## Contexte
                Les données tiennent sur un poste.

                ## Décision
                On garde SQLite.

                ## Conséquences
                Pas de serveur à administrer.
                """;
        List<Section> sections = Sections.ofText("docs:x/conception/persistance.docx", "Choix du mode de persistance", text);
        assertThat(sections).singleElement().satisfies(sec -> assertThat(sec.kind()).isEqualTo(KnowledgeKind.ADR));
    }

    @Test
    void adrAsciiDocAvecStatut() {
        String text = """
                = Choix du cache

                == Statut
                Accepté

                == Contexte
                Jira répond lentement.

                == Décision
                Un cache local des tickets.
                """;
        List<Section> sections = Sections.ofText("src:r/docs/conception/cache.adoc", "Choix du cache", text);
        assertThat(sections).singleElement().satisfies(sec -> {
            assertThat(sec.kind()).isEqualTo(KnowledgeKind.ADR);
            assertThat(sec.adr()).isEqualTo(AdrStatus.Statement.of(AdrStatus.ACCEPTED, null));
        });
    }

    @Test
    void titresAsciiDocDecoupentUnDocumentOrdinaire() {
        String text = """
                = Guide d'installation

                == Prérequis
                Java 25.

                == Lancement
                Double-cliquer.
                """;
        assertThat(Sections.ofText("docs:x/guide.docx", "Guide d'installation", text)).extracting(Section::title)
                .containsExactly("Guide d'installation — Prérequis", "Guide d'installation — Lancement");
    }

    @Test
    void documentQuiParleDeDecisionResteDeLaDocumentation() {
        String text = """
                # Comité

                ## Décisions
                Le comité tranche.
                """;
        assertThat(Sections.ofText("docs:x/comite.docx", "Comité", text))
                .allSatisfy(sec -> assertThat(sec.kind()).isEqualTo(KnowledgeKind.DOC_SECTION));
    }
}
