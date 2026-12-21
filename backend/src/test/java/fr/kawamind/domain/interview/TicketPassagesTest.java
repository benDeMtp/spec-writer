package fr.kawamind.domain.interview;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** T029 (037, R6) : le texte d'un ticket découpé en passages relus en séance. */
class TicketPassagesTest {

    @Test
    void parTitres() {
        var passages = TicketPassages.of("""
                Introduction du ticket.

                ## Contexte
                Les clients paient en ligne.

                ### Règles de gestion
                - carte
                - virement
                # Hors périmètre
                Le paiement différé.""");
        assertThat(passages).extracting(TicketPassages.Passage::key)
                .containsExactly("P-01", "P-02", "P-03", "P-04");
        assertThat(passages.get(0).title()).isEqualTo("Introduction du ticket.");
        assertThat(passages.get(0).text()).isEqualTo("Introduction du ticket.");
        assertThat(passages.get(1).title()).isEqualTo("Contexte");
        assertThat(passages.get(1).text()).isEqualTo("## Contexte\nLes clients paient en ligne.");
        assertThat(passages.get(2).title()).isEqualTo("Règles de gestion");
        assertThat(passages.get(2).text()).contains("- virement");
        assertThat(passages.get(3).title()).isEqualTo("Hors périmètre");
        assertThat(passages.get(3).number()).isEqualTo(4);
    }

    @Test
    void sansTitreParParagraphes() {
        var passages = TicketPassages.of("Premier paragraphe.\nSuite du premier.\n\n\nDeuxième paragraphe.");
        assertThat(passages).extracting(TicketPassages.Passage::text)
                .containsExactly("Premier paragraphe.\nSuite du premier.", "Deuxième paragraphe.");
    }

    @Test
    void unTitreDeNiveauQuatreNeCoupePas() {
        assertThat(TicketPassages.of("## A\ntexte\n#### détail\nsuite")).hasSize(1);
    }

    @Test
    void titreBorneAuxPremiersMots() {
        String long_ = "mot ".repeat(40).strip();
        var p = TicketPassages.of(long_).getFirst();
        assertThat(p.title()).hasSizeLessThanOrEqualTo(80).endsWith("…");
    }

    @Test
    void auPlus99PassagesLaFinRegroupee() {
        String text = IntStream.rangeClosed(1, 120).mapToObj(i -> "## Titre " + i + "\nTexte " + i)
                .collect(Collectors.joining("\n"));
        var passages = TicketPassages.of(text);
        assertThat(passages).hasSize(99);
        assertThat(passages.getLast().key()).isEqualTo("P-99");
        assertThat(passages.getLast().text()).contains("Texte 99").contains("Texte 120");
    }

    @Test
    void texteVide() {
        assertThat(TicketPassages.of("  \n ")).isEmpty();
        assertThat(TicketPassages.of(null)).isEmpty();
    }

    @Test
    void cleEtLibelle() {
        var p = TicketPassages.of("## Contexte\nx").getFirst();
        assertThat(TicketPassages.find(TicketPassages.of("## Contexte\nx"), "P-01")).contains(p);
        assertThat(TicketPassages.find(TicketPassages.of("## Contexte\nx"), "P-02")).isEmpty();
        assertThat(p.label(fr.kawamind.domain.session.Language.FR)).isEqualTo("Passage 1 — Contexte");
        assertThat(p.label(fr.kawamind.domain.session.Language.EN)).isEqualTo("Passage 1 — Contexte");
    }
}
