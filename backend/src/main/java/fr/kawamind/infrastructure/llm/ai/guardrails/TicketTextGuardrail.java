package fr.kawamind.infrastructure.llm.ai.guardrails;

import fr.kawamind.infrastructure.llm.ai.LlmOutputs;
import jakarta.enterprise.context.ApplicationScoped;

/** Sortie lue par {@link LlmOutputs#ticketText(String)}, redemandée si elle n'est pas conforme (037). */
@ApplicationScoped
public class TicketTextGuardrail extends JsonOutputGuardrail {

    public TicketTextGuardrail() {
        super(LlmOutputs::ticketText);
    }
}
