package fr.kawamind.domain.sync;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Le ticket d'une story liée a changé dans Jira (035, research R5) : quelle story, quel ticket.
 * Jamais le texte du ticket.
 *
 * @param title nom de la story
 */
public record TicketChanged(UUID id, UUID projectId, UUID sessionId, String issueKey, String title, Instant at) {

    public TicketChanged {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(sessionId, "sessionId");
        Objects.requireNonNull(issueKey, "issueKey");
        Objects.requireNonNull(at, "at");
    }
}
