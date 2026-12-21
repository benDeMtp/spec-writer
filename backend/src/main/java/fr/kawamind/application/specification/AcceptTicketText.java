package fr.kawamind.application.specification;

import fr.kawamind.application.jira.TicketTextEditing;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.jira.LinkedJiraTicket;
import fr.kawamind.domain.port.InterviewRepository;
import java.util.UUID;

/**
 * Acceptation d'une proposition de texte de ticket (037, US1) : elle devient le texte du ticket,
 * historisée, à condition que le texte n'ait pas changé depuis la proposition.
 */
public class AcceptTicketText {

    private final TicketTextEditing editing;
    private final TicketTextProposals proposals;
    /** Séances (021) : la révision d'une séance appliquée y est notée ; nul sans séance. */
    private InterviewRepository interviews;

    public AcceptTicketText(TicketTextEditing editing, TicketTextProposals proposals) {
        this.editing = editing;
        this.proposals = proposals;
    }

    public AcceptTicketText withInterviews(InterviewRepository interviews) {
        this.interviews = interviews;
        return this;
    }

    public LinkedJiraTicket accept(UUID sessionId, UUID proposalId) {
        TicketTextProposals.Proposal p = proposals.find(sessionId, proposalId)
                .orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND,
                        "Cette proposition a expiré : demandez-en une nouvelle."));
        if (p.stale(editing.current(sessionId).hash())) {
            throw new DomainException(ErrorCode.STALE_PROPOSAL);
        }
        LinkedJiraTicket applied = editing.apply(sessionId, p.text(), p.origin().edit(), p.conversationId(),
                p.interviewId());
        proposals.take(sessionId, proposalId);
        if (p.interviewId() != null && interviews != null) {
            // la révision de la séance est appliquée au texte du ticket (version 0)
            interviews.specs(p.interviewId()).stream().filter(s -> s.sessionId().equals(sessionId)).findFirst()
                    .ifPresent(s -> interviews.saveSpec(s.withApplied(0)));
        }
        return applied;
    }
}
