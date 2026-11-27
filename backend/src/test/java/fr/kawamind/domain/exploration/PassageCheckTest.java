package fr.kawamind.domain.exploration;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/** 025, research.md R3 : un passage n'atteint l'agent principal que pris mot pour mot dans la source. */
class PassageCheckTest {

    static final String DOC = """
            Introduction du cahier.

            # Objet
            Le cahier décrit les règles de gestion des rendez-vous.

            # Conflits d'agenda
            Lorsqu’une modification crée un chevauchement, le commercial est alerté
            et la tâche planifiée reste prioritaire.
            """;

    final List<DocumentSections.Section> sections = DocumentSections.of("Règles", DOC);

    @Test
    void sectionsNumeroteesCommeLIndex() {
        assertThat(sections).extracting(DocumentSections.Section::n).containsExactly(0, 1, 2);
        assertThat(sections.get(2).title()).isEqualTo("Règles — Conflits d'agenda");
        assertThat(sections.get(0).title()).isEqualTo("Règles");
    }

    @Test
    void passageTrouveDansSaSectionEstGardeAvecLeTexteDeLaSource() {
        PassageCheck.Checked c = PassageCheck.verify(sections, List.of(new RenderedPassage(2,
                "Lorsqu'une modification crée un chevauchement, le commercial est alerté et la tâche planifiée")));
        assertThat(c.kept()).singleElement().satisfies(p -> {
            assertThat(p.section()).isEqualTo(2);
            // apostrophe typographique et saut de ligne de la source, pas ceux du modèle
            assertThat(p.text()).isEqualTo(
                    "Lorsqu’une modification crée un chevauchement, le commercial est alerté\net la tâche planifiée");
        });
        assertThat(c.discarded()).isZero();
        assertThat(c.corrected()).isZero();
    }

    @Test
    void passageDansUneAutreSectionEstGardeAvecLAncreCorrigee() {
        PassageCheck.Checked c = PassageCheck.verify(sections,
                List.of(new RenderedPassage(2, "Le cahier décrit les règles de gestion des rendez-vous.")));
        assertThat(c.kept()).singleElement().satisfies(p -> assertThat(p.section()).isEqualTo(1));
        assertThat(c.corrected()).isEqualTo(1);
    }

    @Test
    void passageReformuleOuInventeEstEcarte() {
        PassageCheck.Checked c = PassageCheck.verify(sections, List.of(
                new RenderedPassage(2, "En cas de chevauchement, on alerte le commercial."),
                new RenderedPassage(9, "Le cahier décrit les règles de gestion des rendez-vous.")));
        assertThat(c.kept()).singleElement().satisfies(p -> assertThat(p.section()).isEqualTo(1));
        assertThat(c.discarded()).isEqualTo(1);
        assertThat(c.corrected()).isEqualTo(1);
    }

    @Test
    void doublonsEtPassagesVidesNeComptentQuUneFois() {
        PassageCheck.Checked c = PassageCheck.verify(sections, List.of(
                new RenderedPassage(1, "Le cahier décrit les règles"),
                new RenderedPassage(1, "Le cahier décrit   les règles"),
                new RenderedPassage(1, "   ")));
        assertThat(c.kept()).hasSize(1);
        // un passage vide est ignoré, pas écarté
        assertThat(c.discarded()).isZero();
    }

    @Test
    void passagesRendusDansLOrdreDuDocument() {
        PassageCheck.Checked c = PassageCheck.verify(sections, List.of(
                new RenderedPassage(2, "la tâche planifiée reste prioritaire."),
                new RenderedPassage(0, "Introduction du cahier.")));
        assertThat(c.kept()).extracting(Passage::section).containsExactly(0, 2);
    }
}
