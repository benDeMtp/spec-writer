package fr.kawamind.infrastructure.web;

import static fr.kawamind.support.LocalApi.api;
import static org.assertj.core.api.Assertions.assertThat;

import fr.kawamind.domain.jira.TicketTextEdit;
import fr.kawamind.domain.port.TicketTextEdits;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** T005 (037) : {@code ticket_text_edit} (V46). */
@QuarkusTest
@org.junit.jupiter.api.parallel.Isolated
class TicketTextEditsIT {

    static final Instant T0 = Instant.parse("2026-12-21T09:00:00Z");

    @Inject
    TicketTextEdits edits;

    @Test
    void historiqueLePlusRecentDAbordEtSuppressionDeLaStory() {
        SessionResourceIT.copilotConsent(true);
        String id = SessionResourceIT.create("IT-OK retouches du ticket").getString("id");
        UUID session = UUID.fromString(id);
        UUID conversation = UUID.randomUUID();
        TicketTextEdit first = TicketTextEdit.of(UUID.randomUUID(), session, T0, TicketTextEdit.Origin.MANUAL, "a", "b", null, null);
        TicketTextEdit second = TicketTextEdit.of(UUID.randomUUID(), session, T0.plusSeconds(60), TicketTextEdit.Origin.AI, "b", "c",
                conversation, null);
        TicketTextEdit third = TicketTextEdit.of(UUID.randomUUID(), session, T0.plusSeconds(120), TicketTextEdit.Origin.JIRA, "c", "d",
                null, null);
        edits.save(first);
        edits.save(second);
        edits.save(third);
        assertThat(edits.latest(session, 2)).containsExactly(third, second);
        assertThat(edits.latest(session, 50)).hasSize(3);

        api().delete("/api/sessions/" + id).then().statusCode(204);
        assertThat(edits.latest(session, 50)).isEmpty();
    }
}
