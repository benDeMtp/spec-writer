package fr.kawamind.application.conversation;

import fr.kawamind.application.jira.TicketTextEditing;
import fr.kawamind.application.specification.TicketTextProposals;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.jira.LinkedJiraTicket;
import fr.kawamind.domain.port.ConversationLlm.DiscussionLine;
import fr.kawamind.domain.port.TicketTextLlm;
import fr.kawamind.domain.session.Language;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Texte de ticket retouché par le modèle d'après la discussion, ou les décisions d'une séance (037,
 * US1, R2) : la proposition est gardée pour être relue par diff, rien n'est appliqué.
 */
public class ProposeTicketText {

    /** Résultat : une proposition, ou rien à changer et pourquoi. */
    public sealed interface Outcome {
    }

    public record Proposed(TicketTextProposals.Proposal proposal) implements Outcome {
    }

    public record Unchanged(String reason) implements Outcome {
    }

    private final TicketTextEditing editing;
    private final TicketTextLlm llm;
    private final TicketTextProposals proposals;

    public ProposeTicketText(TicketTextEditing editing, TicketTextLlm llm, TicketTextProposals proposals) {
        this.editing = editing;
        this.llm = llm;
        this.proposals = proposals;
    }

    /** Vrai pour une story liée à un ticket, pas encore rédigée. */
    public boolean applies(UUID sessionId) {
        try {
            editing.current(sessionId);
            return true;
        } catch (DomainException e) {
            if (e.code() == ErrorCode.TICKET_TEXT_UNAVAILABLE) {
                return false;
            }
            throw e;
        }
    }

    /** Texte courant du ticket de la story. */
    public String text(UUID sessionId) {
        return editing.current(sessionId).text();
    }

    public Optional<TicketTextProposals.Proposal> proposal(UUID sessionId, UUID proposalId) {
        return proposals.find(sessionId, proposalId);
    }

    public Outcome propose(UUID sessionId, Language language, String memory, List<DiscussionLine> discussion,
            String decisions, TicketTextProposals.Origin origin, UUID conversationId, UUID interviewId) {
        TicketTextEditing.Current current = editing.current(sessionId);
        TicketTextLlm.Revision revision = llm.revise(new TicketTextLlm.Request(language, current.session().name(),
                current.text(), memory, discussion, decisions));
        if (revision == null) {
            throw new DomainException(ErrorCode.LLM_INVALID_OUTPUT);
        }
        if (!revision.changed()) {
            return new Unchanged(revision.summary());
        }
        String text = revision.text() == null ? "" : revision.text().replace("\r\n", "\n").strip();
        if (text.isEmpty() || text.length() > LinkedJiraTicket.MAX_IMPORTED_TEXT) {
            throw new DomainException(ErrorCode.LLM_INVALID_OUTPUT,
                    "Le modèle n'a pas rendu un texte de ticket utilisable. Réessayez.");
        }
        if (text.equals(current.text())) {
            return new Unchanged(revision.summary());
        }
        return new Proposed(proposals.propose(sessionId, current.text(), text, revision.summary(), origin,
                conversationId, interviewId));
    }
}
