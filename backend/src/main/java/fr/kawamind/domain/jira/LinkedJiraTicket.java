package fr.kawamind.domain.jira;

import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import java.time.Instant;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Lien entre une session et un ticket Jira (data-model.md, LinkedJiraTicket ; FR-042, FR-046 à
 * FR-048). Un ticket au plus par session et une session au plus par ticket.
 */
public record LinkedJiraTicket(
        UUID sessionId,
        String issueKey,
        String issueUrl,
        String issueType,
        int linkedVersionNumber,
        Instant lastKnownUpdated,
        String lastKnownDescriptionHash,
        Instant createdOrImportedAt,
        Instant lastPushedAt,
        SyncState syncState,
        String importedText) {

    /** Longueur maximale du texte gardé d'un ticket repris tel quel (V38). */
    public static final int MAX_IMPORTED_TEXT = 100_000;

    public static final Pattern KEY = Pattern.compile("[A-Z][A-Z0-9_]+-\\d+");

    public enum SyncState {
        IN_SYNC,
        LOCAL_AHEAD,
        CONFLICT
    }

    public LinkedJiraTicket {
        if (issueKey == null || !KEY.matcher(issueKey).matches()) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Clé de ticket Jira invalide.");
        }
        if (importedText != null && importedText.length() > MAX_IMPORTED_TEXT) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Le texte du ticket est trop long.");
        }
    }

    /** Lien sans texte gardé (avant la 026, ou import avec rédaction). */
    public LinkedJiraTicket(UUID sessionId, String issueKey, String issueUrl, String issueType, int linkedVersionNumber,
            Instant lastKnownUpdated, String lastKnownDescriptionHash, Instant createdOrImportedAt, Instant lastPushedAt,
            SyncState syncState) {
        this(sessionId, issueKey, issueUrl, issueType, linkedVersionNumber, lastKnownUpdated, lastKnownDescriptionHash,
                createdOrImportedAt, lastPushedAt, syncState, null);
    }

    /** Ticket repris tel quel (026) : aucune version liée, texte complet gardé. */
    public static LinkedJiraTicket asIs(UUID sessionId, String issueKey, String issueUrl, String issueType,
            Instant updated, String descriptionHash, String text, Instant now) {
        return new LinkedJiraTicket(sessionId, issueKey, issueUrl, issueType, 0, updated, descriptionHash, now, null,
                SyncState.IN_SYNC, text);
    }

    /** Texte du ticket repris à nouveau dans une story encore sans version (026, R7). */
    public LinkedJiraTicket textRefreshed(Instant updated, String descriptionHash, String text) {
        return new LinkedJiraTicket(sessionId, issueKey, issueUrl, issueType, linkedVersionNumber, updated,
                descriptionHash, createdOrImportedAt, lastPushedAt, SyncState.IN_SYNC, text);
    }

    /**
     * Texte d'une story encore sans version retouché dans l'outil (037, research R1) : le texte
     * remplace celui du ticket et attend d'être envoyé ; la référence Jira ne bouge pas. Un conflit
     * en cours le reste.
     */
    public LinkedJiraTicket textEdited(String text) {
        if (linkedVersionNumber > 0) {
            throw new DomainException(ErrorCode.TICKET_TEXT_UNAVAILABLE,
                    "La spécification de cette story est rédigée : c'est elle qui se modifie, plus le texte du ticket.");
        }
        if (text == null || text.isBlank()) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Le texte du ticket ne peut pas être vide.");
        }
        SyncState next = syncState == SyncState.CONFLICT ? SyncState.CONFLICT : SyncState.LOCAL_AHEAD;
        return new LinkedJiraTicket(sessionId, issueKey, issueUrl, issueType, linkedVersionNumber, lastKnownUpdated,
                lastKnownDescriptionHash, createdOrImportedAt, lastPushedAt, next, text);
    }

    public static boolean isKey(String value) {
        return value != null && KEY.matcher(value).matches();
    }

    /** Une version locale plus récente que la dernière envoyée ou importée. */
    /** Nouvelle version locale. Un conflit en cours le reste : seule sa résolution le lève. */
    public LinkedJiraTicket localAhead() {
        SyncState next = syncState == SyncState.CONFLICT ? SyncState.CONFLICT : SyncState.LOCAL_AHEAD;
        return with(linkedVersionNumber, lastKnownUpdated, lastKnownDescriptionHash, lastPushedAt, next);
    }

    /** Fusion acceptée : l'état Jira lu pour la fusion devient la référence, la version locale reste à envoyer. */
    public LinkedJiraTicket merged(Instant updated, String descriptionHash) {
        return with(linkedVersionNumber, updated, descriptionHash, lastPushedAt, SyncState.LOCAL_AHEAD);
    }

    public LinkedJiraTicket conflict() {
        return with(linkedVersionNumber, lastKnownUpdated, lastKnownDescriptionHash, lastPushedAt, SyncState.CONFLICT);
    }

    /** Après un envoi réussi : l'état Jira relu devient la référence. */
    public LinkedJiraTicket pushed(int version, Instant updated, String descriptionHash, Instant at) {
        return with(version, updated, descriptionHash, at, SyncState.IN_SYNC);
    }

    /** Après la reprise de la version Jira : la version importée devient la référence. */
    public LinkedJiraTicket reimported(int version, Instant updated, String descriptionHash) {
        return with(version, updated, descriptionHash, lastPushedAt, SyncState.IN_SYNC);
    }

    /**
     * Après la suppression locale d'une version (FR-017 de 002, research.md R8) : si c'était la
     * version liée, le lien passe à la dernière restante ({@code 0} s'il n'en reste aucune), qui
     * n'est pas celle de Jira ; sinon le ticket redevient à jour quand plus aucune version locale ne
     * dépasse la version liée. Un conflit en cours le reste.
     */
    public LinkedJiraTicket afterVersionDeleted(int deleted, int latestRemaining) {
        if (deleted == linkedVersionNumber) {
            SyncState next = syncState == SyncState.CONFLICT ? SyncState.CONFLICT : SyncState.LOCAL_AHEAD;
            return with(latestRemaining, lastKnownUpdated, lastKnownDescriptionHash, lastPushedAt, next);
        }
        SyncState next = syncState == SyncState.LOCAL_AHEAD && latestRemaining <= linkedVersionNumber
                ? SyncState.IN_SYNC : syncState;
        return with(linkedVersionNumber, lastKnownUpdated, lastKnownDescriptionHash, lastPushedAt, next);
    }

    private LinkedJiraTicket with(int version, Instant updated, String hash, Instant pushedAt, SyncState state) {
        return new LinkedJiraTicket(sessionId, issueKey, issueUrl, issueType, version, updated, hash,
                createdOrImportedAt, pushedAt, state, importedText);
    }
}
