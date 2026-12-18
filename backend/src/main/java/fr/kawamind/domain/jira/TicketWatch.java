package fr.kawamind.domain.jira;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Surveillance du ticket d'une story liée (035, data-model) : texte de référence posé au dernier
 * échange avec Jira, dernier texte lu dans Jira, et le changement en attente ({@code changedAt}).
 *
 * @param referenceText nul : référence inconnue (lien antérieur à la 035)
 * @param changedAt     nul : pas de changement en attente
 */
public record TicketWatch(UUID sessionId, String issueKey, String referenceText, Instant referenceUpdated,
        String jiraText, Instant jiraUpdated, Instant changedAt, Instant checkedAt) {

    public TicketWatch {
        Objects.requireNonNull(sessionId, "sessionId");
        Objects.requireNonNull(issueKey, "issueKey");
    }

    /** Ligne vide d'un lien jamais relu. */
    public static TicketWatch start(UUID sessionId, String issueKey) {
        return new TicketWatch(sessionId, issueKey, null, null, null, null, null, null);
    }

    public boolean pending() {
        return changedAt != null;
    }

    public boolean referenceKnown() {
        return referenceText != null;
    }

    /** Échange avec Jira (création, envoi, import, reprise, intégration) : le texte devient la référence. */
    public TicketWatch exchanged(String text, Instant updated, Instant at) {
        return new TicketWatch(sessionId, issueKey, text, updated, text, updated, null, at);
    }

    /** Texte lu dans Jira : un changement est posé (une fois) s'il diffère de la référence, effacé sinon. */
    public TicketWatch observed(String text, Instant updated, Instant at) {
        boolean differs = !text.equals(referenceText);
        Instant changed = differs ? (changedAt == null ? at : changedAt) : null;
        return new TicketWatch(sessionId, issueKey, referenceText, referenceUpdated, text, updated, changed, at);
    }
}
