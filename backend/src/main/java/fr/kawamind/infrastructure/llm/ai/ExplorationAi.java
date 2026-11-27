package fr.kawamind.infrastructure.llm.ai;

import dev.langchain4j.model.chat.request.ChatRequestParameters;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.guardrail.OutputGuardrails;
import fr.kawamind.domain.port.ExplorationLlm;
import fr.kawamind.infrastructure.llm.ai.guardrails.ExplorationGuardrail;
import io.quarkiverse.langchain4j.RegisterAiService;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * Exploration d'un document (025, contracts/llm-exploration.md) : consigne {@code explore-document}
 * en système ; demande et sections numérotées balisées par {@code UserMessages.exploration}. Le
 * modèle de l'appel est passé dans les paramètres.
 */
@RegisterAiService(chatLanguageModelSupplier = AppModels.Chat.class,
        chatMemoryProviderSupplier = RegisterAiService.NoChatMemoryProviderSupplier.class)
@ApplicationScoped
public interface ExplorationAi {

    @SystemMessage(fromResource = "prompts/explore-document.txt")
    @UserMessage("{data}")
    @OutputGuardrails(ExplorationGuardrail.class)
    ExplorationLlm.Rendered explore(String data, ChatRequestParameters format);
}
