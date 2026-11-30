package fr.kawamind.infrastructure.llm;

import fr.kawamind.domain.port.ExplorationLlm;
import fr.kawamind.infrastructure.llm.ai.ExplorationAi;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.time.Duration;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/**
 * Port {@link ExplorationLlm} sur l'AI Service {@link ExplorationAi} (025, research R6) : délai de
 * rédaction, schéma strict, modèle de l'appel dans les paramètres.
 */
@ApplicationScoped
public class LangChainExplorationLlm implements ExplorationLlm {

    private final ExplorationAi ai;
    private final Duration timeout;

    @Inject
    public LangChainExplorationLlm(ExplorationAi ai,
            @ConfigProperty(name = "specwriter.llm.timeout.drafting", defaultValue = "600s") Duration timeout) {
        this.ai = ai;
        this.timeout = timeout;
    }

    @Override
    public Rendered explore(Prompt prompt, String modelId) {
        return AiCalls.call(timeout,
                () -> ai.explore(UserMessages.exploration(prompt), LlmSchemas.params(LlmSchemas.EXPLORATION, modelId)));
    }
}
