package fr.kawamind.infrastructure.llm.ai.guardrails;

import fr.kawamind.infrastructure.llm.ai.LlmOutputs;
import jakarta.enterprise.context.ApplicationScoped;

/** Sortie lue par {@link LlmOutputs#exploration(String)}, redemandée si elle n'est pas conforme (025). */
@ApplicationScoped
public class ExplorationGuardrail extends JsonOutputGuardrail {

    public ExplorationGuardrail() {
        super(LlmOutputs::exploration);
    }
}
