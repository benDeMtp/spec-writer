package fr.kawamind.application.jira;

import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.jira.ConflictDetector;
import fr.kawamind.domain.jira.ConflictResolution;
import fr.kawamind.domain.jira.IssueTrackerException;
import fr.kawamind.domain.jira.JiraIssue;
import fr.kawamind.domain.jira.LinkedJiraTicket;
import fr.kawamind.domain.port.ClockPort;
import fr.kawamind.domain.port.IssueTracker;
import fr.kawamind.domain.port.LinkedTicketRepository;
import fr.kawamind.domain.port.TextDiff;
import fr.kawamind.domain.port.WikiMarkup;
import fr.kawamind.domain.session.SpecificationLock;
import java.time.Instant;
import java.util.UUID;

/**
 * Envoi dans Jira du texte retouché d'une story pas encore rédigée (037, US2, research R5) : la
 * description du ticket devient le texte retouché. Jira est relu juste avant l'écriture ; s'il a
 * changé depuis la dernière lecture, rien n'est écrit sans un choix explicite : écraser, ou reprendre
 * la version Jira (sans modèle). Le conflit montre le diff Jira de la 035.
 */
public class PushTicketText {

    public sealed interface Outcome {
    }

    public record Pushed(LinkedJiraTicket ticket) implements Outcome {
    }

    public record Conflict(String jiraDescriptionMarkdown, String localMarkdown, Instant jiraUpdated, String jiraDiff,
            boolean referenceKnown) implements Outcome {
    }

    public record TakenFromJira(LinkedJiraTicket ticket) implements Outcome {
    }

    private final IssueTracker tracker;
    private final JiraAccess jira;
    private final WikiMarkup markup;
    private final LinkedTicketRepository tickets;
    private final TicketTextEditing editing;
    private final ClockPort clock;
    private TicketReferences references;
    private TextDiff diff;

    public PushTicketText(IssueTracker tracker, JiraAccess jira, WikiMarkup markup, LinkedTicketRepository tickets,
            TicketTextEditing editing, ClockPort clock) {
        this.tracker = tracker;
        this.jira = jira;
        this.markup = markup;
        this.tickets = tickets;
        this.editing = editing;
        this.clock = clock;
    }

    public PushTicketText withReferences(TicketReferences ticketReferences) {
        this.references = ticketReferences;
        return this;
    }

    public PushTicketText withDiff(TextDiff textDiff) {
        this.diff = textDiff;
        return this;
    }

    public Outcome run(UUID sessionId, boolean confirm, ConflictResolution resolution) {
        if (!confirm) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "L'envoi vers Jira doit être confirmé.");
        }
        if (resolution == ConflictResolution.INTEGRATE) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED,
                    "Pour le texte d'un ticket, écrasez avec votre texte ou reprenez la version Jira.");
        }
        SpecificationLock.requireEditable(editing.sessions(), sessionId);
        TicketTextEditing.Current current = editing.current(sessionId);
        LinkedJiraTicket ticket = current.ticket();
        JiraAccess.Target target = jira.require();
        JiraIssue inJira = GetJiraIssue.read(tracker, target, ticket.issueKey());
        boolean changed = ConflictDetector.changedSince(ticket, inJira.updated(), inJira.description());
        if (!changed || resolution == ConflictResolution.OVERWRITE) {
            return push(target, ticket, current.text());
        }
        if (resolution == null) {
            tickets.save(ticket.conflict());
            String reference = references == null ? null
                    : references.reference(sessionId, ticket.issueKey()).orElse(null);
            String jiraDiff = reference == null || diff == null ? null
                    : diff.unified(reference, references.text(inJira, ticket.issueUrl()), "Référence", "Jira");
            return new Conflict(markup.toMarkdown(inJira.description(), ticket.issueUrl()), current.text(),
                    inJira.updated(), jiraDiff, reference != null);
        }
        LinkedJiraTicket taken = editing.takenFromJira(sessionId,
                markup.toMarkdown(inJira.description(), ticket.issueUrl()), inJira.updated(),
                ConflictDetector.hash(inJira.description()));
        exchanged(sessionId, inJira, ticket.issueUrl());
        return new TakenFromJira(taken);
    }

    private Pushed push(JiraAccess.Target target, LinkedJiraTicket ticket, String text) {
        try {
            tracker.updateDescription(target.endpoint(), ticket.issueKey(), markup.toWiki(text));
        } catch (IssueTrackerException e) {
            throw e.toDomain();
        }
        // la référence est ce que Jira renvoie après l'écriture ; le texte local reste tel que saisi
        JiraIssue written = GetJiraIssue.read(tracker, target, ticket.issueKey());
        LinkedJiraTicket pushed = ticket.pushed(0, written.updated(), ConflictDetector.hash(written.description()),
                clock.now());
        tickets.save(pushed);
        exchanged(ticket.sessionId(), written, ticket.issueUrl());
        return new Pushed(pushed);
    }

    private void exchanged(UUID sessionId, JiraIssue issue, String issueUrl) {
        if (references != null && issue != null) {
            references.exchanged(sessionId, issue, issueUrl);
        }
    }
}
