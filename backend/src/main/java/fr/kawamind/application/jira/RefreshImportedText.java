package fr.kawamind.application.jira;

import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.jira.ConflictDetector;
import fr.kawamind.domain.jira.JiraIssue;
import fr.kawamind.domain.jira.LinkedJiraTicket;
import fr.kawamind.domain.knowledge.KnowledgeKind;
import fr.kawamind.domain.port.ClockPort;
import fr.kawamind.domain.port.IssueTracker;
import fr.kawamind.domain.port.KnowledgeIndex;
import fr.kawamind.domain.port.LinkedTicketRepository;
import fr.kawamind.domain.port.SessionRepository;
import fr.kawamind.domain.port.SpecificationRepository;
import fr.kawamind.domain.port.WikiMarkup;
import fr.kawamind.domain.question.Questionnaire;
import fr.kawamind.domain.session.Need;
import fr.kawamind.domain.session.Session;
import fr.kawamind.domain.session.SpecificationLock;
import java.util.UUID;

/**
 * Ticket d'une story reprise telle quelle (026, R7) : dit s'il a changé dans Jira depuis l'import,
 * d'après l'index Jira synchronisé, et reprend son texte tant que la story n'a aucune version.
 * Aucun appel au modèle, aucune écriture dans Jira.
 */
public class RefreshImportedText {

    public record Refreshed(Session session, LinkedJiraTicket ticket) {
    }

    private final IssueTracker tracker;
    private final JiraAccess jira;
    private final WikiMarkup markup;
    private final SessionRepository sessions;
    private final SpecificationRepository versions;
    private final LinkedTicketRepository tickets;
    private final KnowledgeIndex index;
    private final ClockPort clock;
    /** 035 : référence du ticket posée à chaque échange ; nul : non tenue. */
    private TicketReferences references;

    public RefreshImportedText(IssueTracker tracker, JiraAccess jira, WikiMarkup markup, SessionRepository sessions,
            SpecificationRepository versions, LinkedTicketRepository tickets, KnowledgeIndex index, ClockPort clock) {
        this.clock = clock;
        this.tracker = tracker;
        this.jira = jira;
        this.markup = markup;
        this.sessions = sessions;
        this.versions = versions;
        this.tickets = tickets;
        this.index = index;
    }

    /** Le ticket indexé est plus récent que celui lu à l'import ; seulement pour un texte gardé (026). */
    public boolean changed(UUID sessionId, LinkedJiraTicket ticket) {
        if (ticket == null || ticket.importedText() == null || ticket.lastKnownUpdated() == null) {
            return false;
        }
        return sessions.find(sessionId)
                .flatMap(s -> index.find(s.projectId(), new KnowledgeIndex.Key(KnowledgeKind.TICKET, ticket.issueKey(), 0)))
                .map(item -> item.sourceUpdatedAt() != null && item.sourceUpdatedAt().isAfter(ticket.lastKnownUpdated()))
                .orElse(false);
    }

    /**
     * Relit le ticket dans Jira et remplace le texte de la story, refusé dès qu'une version existe ou
     * que la story est implémentée (032).
     */
    public Refreshed run(UUID sessionId) {
        Session session = sessions.find(sessionId).orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND));
        SpecificationLock.requireEditable(sessions, sessionId);
        LinkedJiraTicket ticket = tickets.findBySession(sessionId)
                .orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND));
        if (versions.lastNumber(sessionId) > 0) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED,
                    "Cette story a déjà une spécification : envoyez-la vers Jira pour comparer avec le ticket.");
        }
        JiraAccess.Target target = jira.require();
        JiraIssue issue = GetJiraIssue.read(tracker, target, ticket.issueKey());
        String text = markup.toMarkdown(issue.description(), target.issueUrl(issue.key())).strip();
        Need need = ImportJiraIssue.need(text.length() > Need.MAX_LENGTH ? text.substring(0, Need.MAX_LENGTH) : text,
                issue.summary());
        String kept = text.length() > LinkedJiraTicket.MAX_IMPORTED_TEXT
                ? text.substring(0, LinkedJiraTicket.MAX_IMPORTED_TEXT) : text;
        Session updated = session.withNeed(need, clock.now());
        LinkedJiraTicket refreshed = ticket.textRefreshed(issue.updated(), ConflictDetector.hash(issue.description()),
                kept);
        sessions.save(updated, sessions.questionnaire(sessionId).orElse(Questionnaire.empty()));
        tickets.save(refreshed);
        exchanged(sessionId, issue, ticket.issueUrl());
        return new Refreshed(updated, refreshed);
    }

    /** 035 (R3) : l'échange pose le texte de référence du ticket. */
    public RefreshImportedText withReferences(TicketReferences ticketReferences) {
        this.references = ticketReferences;
        return this;
    }

    private void exchanged(java.util.UUID sessionId, fr.kawamind.domain.jira.JiraIssue issue, String issueUrl) {
        if (references != null && issue != null) {
            references.exchanged(sessionId, issue, issueUrl);
        }
    }
}
