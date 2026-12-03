package fr.kawamind.application.feature;

import fr.kawamind.domain.knowledge.Provenance;
import java.util.Optional;
import java.util.UUID;

/**
 * Page de la feature d'une story, prête à transmettre à l'IA (029, R6, R9) : seulement si la feature
 * est trouvée ou choisie, avec sa source et sa fiabilité ; coupée à la place donnée.
 */
@FunctionalInterface
public interface StoryFeatures {

    Optional<FeatureText> forStory(UUID projectId, UUID sessionId, int room);

    /**
     * {@code ref} : adresse canonique de la page, sans ancre (celle de l'index pour une page aussi
     * indexée) ; {@code text} : sections dans l'ordre jusqu'à la place ; {@code fullText} : page entière,
     * pour l'exploration d'une page coupée ; {@code verified} : version confirmée auprès de Confluence.
     */
    record FeatureText(String ref, String title, String text, boolean truncated, String fullText,
            Provenance provenance, boolean verified) {
    }

    StoryFeatures NONE = (projectId, sessionId, room) -> Optional.empty();
}
