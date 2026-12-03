package fr.kawamind.support;

import fr.kawamind.domain.feature.FeaturePage;
import fr.kawamind.domain.feature.StoryFeature;
import fr.kawamind.domain.port.FeaturePageRepository;
import fr.kawamind.domain.port.StoryFeatureRepository;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Features des stories et pages lues, en mémoire (029). */
public class InMemoryFeatures implements StoryFeatureRepository, FeaturePageRepository {

    public final Map<UUID, StoryFeature> features = new ConcurrentHashMap<>();
    public final Map<String, FeaturePage> pages = new ConcurrentHashMap<>();

    @Override
    public Optional<StoryFeature> find(UUID sessionId) {
        return Optional.ofNullable(features.get(sessionId));
    }

    @Override
    public void save(StoryFeature feature) {
        features.put(feature.sessionId(), feature);
    }

    @Override
    public Optional<FeaturePage> find(UUID projectId, String pageId) {
        return Optional.ofNullable(pages.get(projectId + "/" + pageId));
    }

    @Override
    public void save(FeaturePage page) {
        pages.put(page.projectId() + "/" + page.pageId(), page);
    }
}
