package fr.kawamind.domain.jira;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TicketTextTest {

    @Test
    void titrePuisDescription() {
        assertThat(TicketText.of("Relances", "Le commercial relance.\n")).isEqualTo("# Relances\n\nLe commercial relance.");
    }

    @Test
    void espacesDeFinNormalisesEtTexteVide() {
        assertThat(TicketText.of(" Relances ", "a  \r\nb\t\n\n")).isEqualTo("# Relances\n\na\nb");
        assertThat(TicketText.of("Relances", null)).isEqualTo("# Relances");
        assertThat(TicketText.of(null, "a")).isEqualTo("#\n\na");
    }

    @Test
    void coupeA100000() {
        assertThat(TicketText.of("T", "x".repeat(200_000))).hasSize(TicketText.MAX_LENGTH);
    }
}
