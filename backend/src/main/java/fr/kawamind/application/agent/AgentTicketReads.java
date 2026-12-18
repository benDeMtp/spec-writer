package fr.kawamind.application.agent;

import fr.kawamind.application.jira.WatchTickets;
import fr.kawamind.domain.agent.AgentFeatureRead;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.TicketChangedException;
import fr.kawamind.domain.jira.LinkedJiraTicket;
import fr.kawamind.domain.jira.TicketWatch;
import fr.kawamind.domain.port.AgentFeatureReads;
import fr.kawamind.domain.port.ClockPort;
import fr.kawamind.domain.port.LinkedTicketRepository;
import fr.kawamind.domain.port.TextDiff;
import fr.kawamind.domain.port.TicketWatchRepository;
import java.util.Optional;
import java.util.UUID;
import org.jboss.logging.Logger;

/**
 * Lectures des tickets par connexion d'agent (035, research.md R6) : chaque {@code get_feature}
 * enregistre le texte lu ; les opérations suivantes le comparent au texte Jira actuel, relu par la
 * surveillance, ou au dernier connu si Jira ne répond pas.
 */
public class AgentTicketReads {

    private static final Logger LOG = Logger.getLogger(AgentTicketReads.class);

    /** Ce qui a changé dans le ticket depuis la lecture de la connexion. */
    public record Change(boolean changed, String jiraDiff) {
        public static final Change NONE = new Change(false, null);
    }

    private final AgentFeatureReads reads;
    private final TicketWatchRepository watches;
    private final LinkedTicketRepository tickets;
    private final WatchTickets watch;
    private final TextDiff diff;
    private final ClockPort clock;

    public AgentTicketReads(AgentFeatureReads reads, TicketWatchRepository watches, LinkedTicketRepository tickets,
            WatchTickets watch, TextDiff diff, ClockPort clock) {
        this.reads = reads;
        this.watches = watches;
        this.tickets = tickets;
        this.watch = watch;
        this.diff = diff;
        this.clock = clock;
    }

    /** {@code get_feature} d'une story : le ticket lié est relu, la lecture enregistrée. */
    public Change read(String connection, UUID sessionId) {
        Optional<LinkedJiraTicket> link = tickets.findBySession(sessionId);
        if (link.isEmpty()) {
            return Change.NONE;
        }
        Optional<String> current = current(link.get());
        if (current.isEmpty()) {
            return Change.NONE;
        }
        Change change = compare(connection, link.get().issueKey(), current.get(), sessionId);
        save(connection, link.get().issueKey(), current.get());
        return change;
    }

    /** {@code get_feature} d'un ticket non repris (034) : texte lu dans Jira par l'appelant. */
    public Change read(String connection, String issueKey, String text) {
        Change change = compare(connection, issueKey, text, null);
        save(connection, issueKey, text);
        return change;
    }

    /** {@code next_task} : comparaison sans enregistrer de lecture. */
    public Change peek(String connection, UUID sessionId) {
        Optional<LinkedJiraTicket> link = tickets.findBySession(sessionId);
        if (link.isEmpty()) {
            return Change.NONE;
        }
        return current(link.get()).map(text -> compare(connection, link.get().issueKey(), text, sessionId))
                .orElse(Change.NONE);
    }

    /**
     * {@code start_task}, {@code complete_task} : refus tant que la connexion n'a pas relu un ticket
     * qui a changé depuis sa lecture ; une connexion qui ne l'a jamais lu n'est pas refusée.
     */
    public Change require(String connection, UUID sessionId) {
        Optional<LinkedJiraTicket> link = tickets.findBySession(sessionId);
        if (link.isEmpty() || connection == null) {
            return Change.NONE;
        }
        String key = link.get().issueKey();
        Optional<AgentFeatureRead> previous = reads.find(connection, key);
        Optional<String> current = current(link.get());
        if (previous.isPresent() && current.isPresent() && !previous.get().ticketText().equals(current.get())) {
            throw new TicketChangedException(key, diff.unified(previous.get().ticketText(), current.get(), "Lu", "Jira"));
        }
        return Change.NONE;
    }

    private Change compare(String connection, String issueKey, String current, UUID sessionId) {
        Optional<AgentFeatureRead> previous = connection == null ? Optional.empty() : reads.find(connection, issueKey);
        if (previous.isPresent()) {
            String before = previous.get().ticketText();
            return before.equals(current) ? Change.NONE
                    : new Change(true, diff.unified(before, current, "Lu", "Jira"));
        }
        // première lecture de la connexion : le changement que l'utilisateur n'a pas encore traité
        if (sessionId == null) {
            return Change.NONE;
        }
        return watches.find(sessionId).filter(w -> w.issueKey().equals(issueKey)).filter(TicketWatch::pending)
                .map(w -> new Change(true, w.referenceKnown()
                        ? diff.unified(w.referenceText(), w.jiraText(), "Référence", "Jira") : null))
                .orElse(Change.NONE);
    }

    /** Texte Jira relu par la surveillance ; le dernier connu si Jira ne répond pas. */
    private Optional<String> current(LinkedJiraTicket link) {
        try {
            watch.check(link.sessionId());
        } catch (DomainException unreachable) {
            // le dernier texte connu sert (contracts/agent-api.md)
            LOG.debugf("Ticket %s non relu (%s) : dernier texte connu", link.issueKey(), unreachable.getMessage());
        }
        return watches.find(link.sessionId()).filter(w -> w.issueKey().equals(link.issueKey()))
                .map(TicketWatch::jiraText);
    }

    private void save(String connection, String issueKey, String text) {
        if (connection != null && !connection.isBlank()) {
            reads.save(new AgentFeatureRead(connection, issueKey, text, clock.now()));
        }
    }
}
