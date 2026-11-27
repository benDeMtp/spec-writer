package fr.kawamind.domain.exploration;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/** 025, research.md R8 : la demande et son empreinte, clé du cache des explorations. */
class DemandTest {

    @Test
    void memeDemandeMemeEmpreinteAuxBlancsPres() {
        Demand a = Demand.of("Gérer les  rendez-vous", List.of("Oui", "Les commerciaux"), null);
        Demand b = Demand.of("Gérer les rendez-vous\n", List.of("Oui", "Les commerciaux"), null);
        assertThat(a.hash()).isEqualTo(b.hash()).hasSize(64);
    }

    @Test
    void lOrdreDesReponsesEtLeFocusComptent() {
        Demand a = Demand.of("Besoin", List.of("A", "B"), null);
        assertThat(Demand.of("Besoin", List.of("B", "A"), null).hash()).isNotEqualTo(a.hash());
        assertThat(Demand.of("Besoin", List.of("A", "B"), "@Regles les conflits").hash()).isNotEqualTo(a.hash());
        assertThat(Demand.of("Besoin", List.of("A", "B"), "  ").hash()).isEqualTo(a.hash());
    }

    @Test
    void texteTransmisAuModele() {
        Demand d = Demand.of("Besoin", List.of("R1"), "@Doc focus");
        assertThat(d.text()).contains("Besoin").contains("R1").contains("@Doc focus");
        assertThat(Demand.ofQuestion("Que dit le cahier ?").text()).isEqualTo("Que dit le cahier ?");
        assertThat(Demand.ofQuestion("Que dit le cahier ?").hash())
                .isNotEqualTo(Demand.of("Que dit le cahier ?", List.of(), null).hash());
    }
}
