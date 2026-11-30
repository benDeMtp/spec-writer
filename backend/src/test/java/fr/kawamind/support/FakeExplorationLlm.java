package fr.kawamind.support;

import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.exploration.RenderedPassage;
import fr.kawamind.domain.port.ExplorationLlm;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

/**
 * Exploration simulée (025) : réponse programmée par référence de document, échec programmable,
 * appels comptés ; {@link #barrier} retient chaque appel jusqu'à ce que tous soient lancés.
 */
public class FakeExplorationLlm implements ExplorationLlm {

    public final Map<String, Function<Prompt, Rendered>> answers = new ConcurrentHashMap<>();
    public final Map<String, ErrorCode> failures = new ConcurrentHashMap<>();
    public final List<Prompt> prompts = new CopyOnWriteArrayList<>();
    public final List<String> models = new CopyOnWriteArrayList<>();
    public volatile CountDownLatch barrier;

    /** Rend ces passages pour le document {@code ref}. */
    public FakeExplorationLlm passages(String ref, RenderedPassage... passages) {
        answers.put(ref, p -> new Rendered(List.of(passages), passages.length == 0));
        return this;
    }

    @Override
    public Rendered explore(Prompt prompt, String modelId) {
        prompts.add(prompt);
        models.add(modelId == null ? "<génération>" : modelId);
        CountDownLatch b = barrier;
        if (b != null) {
            b.countDown();
            try {
                if (!b.await(5, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("appels non simultanés");
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        }
        ErrorCode failure = failures.get(prompt.ref());
        if (failure != null) {
            throw new DomainException(failure);
        }
        Function<Prompt, Rendered> answer = answers.get(prompt.ref());
        return answer == null ? new Rendered(List.of(), true) : answer.apply(prompt);
    }
}
