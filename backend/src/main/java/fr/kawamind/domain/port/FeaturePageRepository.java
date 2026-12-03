package fr.kawamind.domain.port;

import fr.kawamind.domain.feature.FeaturePage;
import java.util.Optional;
import java.util.UUID;

/** Texte lu des pages de feature, par projet (029, R3, table {@code feature_page}). */
public interface FeaturePageRepository {

    Optional<FeaturePage> find(UUID projectId, String pageId);

    void save(FeaturePage page);
}
