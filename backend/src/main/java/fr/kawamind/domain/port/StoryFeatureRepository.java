package fr.kawamind.domain.port;

import fr.kawamind.domain.feature.StoryFeature;
import java.util.Optional;
import java.util.UUID;

/** Feature gardée de chaque story (029, R4, table {@code story_feature}). */
public interface StoryFeatureRepository {

    Optional<StoryFeature> find(UUID sessionId);

    void save(StoryFeature feature);
}
