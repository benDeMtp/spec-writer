package fr.kawamind.infrastructure.llm.ai;

import dev.langchain4j.model.chat.request.ChatRequestParameters;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.guardrail.OutputGuardrails;
import fr.kawamind.domain.port.TicketTextLlm;
import fr.kawamind.infrastructure.llm.ai.guardrails.TicketTextGuardrail;
import io.quarkiverse.langchain4j.RegisterAiService;
import jakarta.enterprise.context.ApplicationScoped;

/** Révision du texte d'un ticket repris tel quel (037, opération {@code revise-ticket-text}). */
@RegisterAiService(chatLanguageModelSupplier = AppModels.Chat.class,
        chatMemoryProviderSupplier = RegisterAiService.NoChatMemoryProviderSupplier.class)
@ApplicationScoped
public interface TicketTextAi {

    @SystemMessage(fromResource = "prompts/revise-ticket-text.txt")
    @UserMessage("{data}")
    @OutputGuardrails(TicketTextGuardrail.class)
    TicketTextLlm.Revision revise(String data, ChatRequestParameters format);
}
