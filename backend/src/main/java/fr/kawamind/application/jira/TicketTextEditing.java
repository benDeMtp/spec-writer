package fr.kawamind.application.jira;

import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.jira.LinkedJiraTicket;
import fr.kawamind.domain.jira.TicketTextEdit;
import fr.kawamind.domain.port.ClockPort;
import fr.kawamind.domain.port.IdGenerator;
import fr.kawamind.domain.port.LinkedTicketRepository;
import fr.kawamind.domain.port.SessionRepository;
import fr.kawamind.domain.port.SpecificationRepository;
import fr.kawamind.domain.port.TicketTextEdits;
import fr.kawamind.domain.question.Questionnaire;
import fr.kawamind.domain.session.ImplementationStatus;
import fr.kawamind.domain.session.Need;
import fr.kawamind.domain.session.Session;
import fr.kawamind.domain.session.SpecificationLock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Texte d'un ticket repris tel quel, document de travail d'une story pas encore rédigée (037, R1) :
 * le lit et lui applique une retouche (saisie, proposition acceptée, révision de séance, reprise de
 * Jira), historisée. Le besoin de la story suit le texte, pour qu'une rédaction lancée plus tard
 * parte du texte retouché. Aucun appel au modèle, aucune écriture dans Jira.
 */
public class TicketTextEditing {

    /** Nombre de retouches rendues par l'historique. */
    public static final int HISTORY = 50;

    public record Current(Session session, LinkedJiraTicket ticket, boolean editable) {
        public String text() {
            return ticket.importedText() == null ? "" : ticket.importedText();
        }

        public String hash() {
            return TicketTextEdit.hash(text());
        }
    }

    private final SessionRepository sessions;
    private final SpecificationRepository versions;
    private final LinkedTicketRepository tickets;
    private final TicketTextEdits edits;
    private final ClockPort clock;
    private final IdGenerator ids;

    public TicketTextEditing(SessionRepository sessions, SpecificationRepository versions,
            LinkedTicketRepository tickets, TicketTextEdits edits, ClockPort clock, IdGenerator ids) {
        this.ids = ids;
        this.sessions = sessions;
        this.versions = versions;
        this.tickets = tickets;
        this.edits = edits;
        this.clock = clock;
    }

    /** Texte courant ; {@code TICKET_TEXT_UNAVAILABLE} pour une story non liée ou déjà rédigée. */
    public Current current(UUID sessionId) {
        Session session = sessions.find(sessionId).orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND));
        LinkedJiraTicket ticket = tickets.findBySession(sessionId)
                .orElseThrow(() -> new DomainException(ErrorCode.TICKET_TEXT_UNAVAILABLE,
                        "Cette story n'est pas liée à un ticket Jira."));
        if (versions.lastNumber(sessionId) > 0 || ticket.linkedVersionNumber() > 0) {
            throw new DomainException(ErrorCode.TICKET_TEXT_UNAVAILABLE,
                    "La spécification de cette story est rédigée : c'est elle qui se modifie, plus le texte du ticket.");
        }
        boolean editable = sessions.implementation(sessionId)
                .map(i -> i.status() != ImplementationStatus.IMPLEMENTED).orElse(true);
        return new Current(session, ticket, editable);
    }

    SessionRepository sessions() {
        return sessions;
    }

    public List<TicketTextEdit> history(UUID sessionId) {
        return edits.latest(sessionId, HISTORY);
    }

    /** Applique une retouche ; refusée sur une story implémentée (032). */
    public LinkedJiraTicket apply(UUID sessionId, String text, TicketTextEdit.Origin origin, UUID conversationId,
            UUID interviewId) {
        SpecificationLock.requireEditable(sessions, sessionId);
        Current current = current(sessionId);
        // un texte absent est refusé comme un texte vide, par LinkedJiraTicket.textEdited
        String after = text == null ? "" : text.replace("\r\n", "\n").strip();
        LinkedJiraTicket edited = current.ticket().textEdited(after);
        Instant now = clock.now();
        TicketTextEdit edit = TicketTextEdit.of(ids.next(), sessionId, now, origin, current.text(), after,
                conversationId, interviewId);
        Session session = current.session();
        Need need = need(after, session.need());
        if (!need.equals(session.need())) {
            sessions.save(session.withNeed(need, now), sessions.questionnaire(sessionId).orElse(Questionnaire.empty()));
        }
        tickets.save(edited);
        edits.save(edit);
        return edited;
    }

    /**
     * Saisie de l'utilisateur (US3) : refusée avec {@code STALE_PROPOSAL} si le texte a changé depuis
     * l'ouverture de l'éditeur ({@code baseHash}).
     */
    public LinkedJiraTicket edit(UUID sessionId, String text, String baseHash) {
        SpecificationLock.requireEditable(sessions, sessionId);
        requireBase(current(sessionId), baseHash);
        return apply(sessionId, text, TicketTextEdit.Origin.MANUAL, null, null);
    }

    static void requireBase(Current current, String baseHash) {
        if (baseHash == null || !baseHash.equals(current.hash())) {
            throw new DomainException(ErrorCode.STALE_PROPOSAL);
        }
    }

    /**
     * Reprise de la version Jira (US2, « Reprendre la version Jira ») : le texte Jira, déjà converti,
     * remplace le texte retouché et devient la référence ; la retouche abandonnée reste dans
     * l'historique.
     */
    public LinkedJiraTicket takenFromJira(UUID sessionId, String jiraText, Instant updated, String descriptionHash) {
        SpecificationLock.requireEditable(sessions, sessionId);
        Current current = current(sessionId);
        String text = jiraText == null ? "" : jiraText.strip();
        String kept = text.length() > LinkedJiraTicket.MAX_IMPORTED_TEXT
                ? text.substring(0, LinkedJiraTicket.MAX_IMPORTED_TEXT) : text;
        Instant now = clock.now();
        Session session = current.session();
        Need need = kept.isBlank() ? session.need() : need(kept, session.need());
        if (!need.equals(session.need())) {
            sessions.save(session.withNeed(need, now), sessions.questionnaire(sessionId).orElse(Questionnaire.empty()));
        }
        LinkedJiraTicket taken = current.ticket().textRefreshed(updated, descriptionHash, kept);
        tickets.save(taken);
        if (!kept.isBlank() && !kept.equals(current.text())) {
            edits.save(TicketTextEdit.of(ids.next(), sessionId, now, TicketTextEdit.Origin.JIRA, current.text(), kept,
                    null, null));
        }
        return taken;
    }

    /** Le besoin suit le texte ; un texte trop court pour un besoin garde le besoin actuel. */
    private static Need need(String text, Need current) {
        String cut = text.length() > Need.MAX_LENGTH ? text.substring(0, Need.MAX_LENGTH) : text;
        try {
            return Need.of(cut);
        } catch (DomainException tooShort) {
            return current;
        }
    }
}
