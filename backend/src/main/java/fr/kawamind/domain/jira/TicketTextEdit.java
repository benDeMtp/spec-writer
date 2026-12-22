package fr.kawamind.domain.jira;

import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import java.time.Instant;
import java.util.UUID;

/**
 * Une retouche du texte d'un ticket repris tel quel (037, data-model.md) : texte avant et après,
 * origine, et la discussion ou la séance qui l'a produite.
 */
public record TicketTextEdit(UUID id, UUID sessionId, Instant at, Origin origin, String before, String after,
        UUID conversationId, UUID interviewId) {

    public enum Origin {
        /** Proposition de l'IA acceptée dans la discussion. */
        AI,
        /** Saisie de l'utilisateur. */
        MANUAL,
        /** Révision de fin de séance de relecture. */
        INTERVIEW,
        /** Reprise de la version Jira. */
        JIRA
    }

    public TicketTextEdit {
        if (id == null || sessionId == null || at == null || origin == null) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Retouche du texte du ticket incomplète.");
        }
        before = before == null ? "" : before;
        if (before.length() > LinkedJiraTicket.MAX_IMPORTED_TEXT) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Le texte du ticket est trop long.");
        }
        if (after == null || after.isBlank()) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Le texte du ticket ne peut pas être vide.");
        }
        if (after.length() > LinkedJiraTicket.MAX_IMPORTED_TEXT) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Le texte du ticket est trop long.");
        }
    }

    public static TicketTextEdit of(UUID id, UUID sessionId, Instant at, Origin origin, String before, String after,
            UUID conversationId, UUID interviewId) {
        return new TicketTextEdit(id, sessionId, at, origin, before, after, conversationId, interviewId);
    }

    /** Empreinte d'un texte de ticket : sert à refuser une modification partie d'un texte périmé. */
    public static String hash(String text) {
        return ConflictDetector.hash(text);
    }
}
