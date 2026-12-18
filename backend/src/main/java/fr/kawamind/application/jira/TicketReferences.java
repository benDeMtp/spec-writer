package fr.kawamind.application.jira;

import fr.kawamind.domain.jira.JiraIssue;
import fr.kawamind.domain.jira.TicketText;
import fr.kawamind.domain.jira.TicketWatch;
import fr.kawamind.domain.port.ClockPort;
import fr.kawamind.domain.port.TicketWatchRepository;
import fr.kawamind.domain.port.WikiMarkup;
import java.util.UUID;

/**
 * Texte de référence d'un ticket lié (035, research R3) : posé à chaque échange avec Jira (création,
 * envoi, import, reprise), il sert de point de départ au diff des changements faits dans Jira.
 */
public class TicketReferences {

    private final TicketWatchRepository watches;
    private final WikiMarkup markup;
    private final ClockPort clock;

    /** @param watches nul : aucune référence n'est tenue (tests des cas d'usage antérieurs) */
    public TicketReferences(TicketWatchRepository watches, WikiMarkup markup, ClockPort clock) {
        this.watches = watches;
        this.markup = markup;
        this.clock = clock;
    }

    /** Texte du ticket tel que la surveillance le compare : titre, puis description en Markdown. */
    public String text(JiraIssue issue, String issueUrl) {
        return TicketText.of(issue.summary(), markup.toMarkdown(issue.description(), issueUrl));
    }

    /** Le ticket lu après (ou lors de) l'échange devient la référence ; le changement en attente est effacé. */
    public void exchanged(UUID sessionId, JiraIssue issue, String issueUrl) {
        if (watches == null) {
            return;
        }
        TicketWatch current = watches.find(sessionId).filter(w -> w.issueKey().equals(issue.key()))
                .orElseGet(() -> TicketWatch.start(sessionId, issue.key()));
        watches.save(current.exchanged(text(issue, issueUrl), issue.updated(), clock.now()));
    }

    /** Texte de référence du ticket lié, s'il est connu. */
    public java.util.Optional<String> reference(UUID sessionId, String issueKey) {
        if (watches == null) {
            return java.util.Optional.empty();
        }
        return watches.find(sessionId).filter(w -> w.issueKey().equals(issueKey))
                .map(fr.kawamind.domain.jira.TicketWatch::referenceText);
    }
}
