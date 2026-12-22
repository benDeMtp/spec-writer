package fr.kawamind.domain.jira;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.kawamind.domain.error.DomainException;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** 037 (data-model.md) : une retouche du texte d'un ticket. */
class TicketTextEditTest {

    static final Instant T0 = Instant.parse("2026-12-21T09:00:00Z");

    @Test
    void retoucheValide() {
        UUID session = UUID.randomUUID();
        TicketTextEdit e = TicketTextEdit.of(UUID.randomUUID(), session, T0, TicketTextEdit.Origin.MANUAL, "avant", "après", null, null);
        assertThat(e.id()).isNotNull();
        assertThat(e.sessionId()).isEqualTo(session);
        assertThat(e.before()).isEqualTo("avant");
        assertThat(e.after()).isEqualTo("après");
        assertThat(TicketTextEdit.of(UUID.randomUUID(), session, T0, TicketTextEdit.Origin.AI, "", "x", UUID.randomUUID(), null).before())
                .isEmpty();
    }

    @Test
    void bornes() {
        UUID s = UUID.randomUUID();
        assertThatThrownBy(() -> TicketTextEdit.of(UUID.randomUUID(), s, T0, TicketTextEdit.Origin.MANUAL, "a", " ", null, null))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> TicketTextEdit.of(UUID.randomUUID(), s, T0, null, "a", "b", null, null))
                .isInstanceOf(DomainException.class);
        String big = "a".repeat(LinkedJiraTicket.MAX_IMPORTED_TEXT + 1);
        assertThatThrownBy(() -> TicketTextEdit.of(UUID.randomUUID(), s, T0, TicketTextEdit.Origin.MANUAL, big, "b", null, null))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> TicketTextEdit.of(UUID.randomUUID(), s, T0, TicketTextEdit.Origin.MANUAL, "a", big, null, null))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void empreinteStable() {
        assertThat(TicketTextEdit.hash("texte")).isEqualTo(TicketTextEdit.hash("texte")).hasSize(64);
        assertThat(TicketTextEdit.hash("texte")).isNotEqualTo(TicketTextEdit.hash("texte "));
        assertThat(TicketTextEdit.hash(null)).isEqualTo(TicketTextEdit.hash(""));
    }
}
