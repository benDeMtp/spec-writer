package fr.kawamind.infrastructure.llm;

import fr.kawamind.domain.port.TicketTextLlm;
import fr.kawamind.infrastructure.llm.ai.TicketTextAi;
import java.time.Duration;

/** Texte d'un ticket retouché par le modèle (037), sur son AI Service. */
public class LangChainTicketTextLlm implements TicketTextLlm {

    private final TicketTextAi ai;
    private final Duration drafting;

    public LangChainTicketTextLlm(TicketTextAi ai, Duration drafting) {
        this.ai = ai;
        this.drafting = drafting;
    }

    @Override
    public Revision revise(Request request) {
        return AiCalls.call(drafting, () -> ai.revise(UserMessages.reviseTicketText(request),
                LlmSchemas.params(LlmSchemas.TICKET_TEXT)));
    }
}
