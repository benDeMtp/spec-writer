package fr.kawamind.application.exploration;

import fr.kawamind.domain.consent.ConsentPolicy;
import fr.kawamind.domain.consent.ConsentService;
import fr.kawamind.domain.exploration.Demand;
import fr.kawamind.domain.exploration.Exploration;
import fr.kawamind.domain.exploration.ExplorationRequest;
import java.util.Optional;
import java.util.UUID;

/**
 * Exploration d'un document à la demande de l'agent de la conversation (025, US2, research.md R9) :
 * le document entier, la question comme demande, le même cache et la même vérification que la
 * rédaction. Refus en vocabulaire métier pour un document introuvable, une question hors bornes ou
 * un accord absent.
 */
public class ExploreDocument {

    static final int MIN_QUESTION = 3;
    static final int MAX_QUESTION = 500;

    /** Document entier d'une référence du projet. */
    @FunctionalInterface
    public interface Documents {
        Optional<ExplorationRequest> whole(UUID projectId, String ref);
    }

    /** L'exploration et son document, ou le motif d'un refus. */
    public record Result(ExplorationRequest request, Exploration exploration, String refusal) {

        static Result refused(String reason) {
            return new Result(null, null, reason);
        }
    }

    private final Documents documents;
    private final ExploreKnowledge explore;
    private final ConsentPolicy consent;

    public ExploreDocument(Documents documents, ExploreKnowledge explore, ConsentPolicy consent) {
        this.documents = documents;
        this.explore = explore;
        this.consent = consent;
    }

    public Result run(UUID projectId, String ref, String question) {
        String q = question == null ? "" : question.strip();
        if (q.length() < MIN_QUESTION || q.length() > MAX_QUESTION) {
            return Result.refused("la question demande de " + MIN_QUESTION + " à " + MAX_QUESTION + " caractères");
        }
        if (consent != null && !consent.isGranted(ConsentService.COPILOT)) {
            return Result.refused("votre accord pour GitHub Copilot est nécessaire");
        }
        Optional<ExplorationRequest> request = projectId == null ? Optional.empty() : documents.whole(projectId, ref);
        if (request.isEmpty() || request.get().text().isBlank()) {
            return Result.refused("document introuvable");
        }
        Exploration x = explore.exploreOne(projectId, request.get(), Demand.ofQuestion(q));
        if (x.outcome() == Exploration.Outcome.FAILED) {
            return new Result(request.get(), x, "exploration impossible : " + x.failure());
        }
        return new Result(request.get(), x, null);
    }
}
