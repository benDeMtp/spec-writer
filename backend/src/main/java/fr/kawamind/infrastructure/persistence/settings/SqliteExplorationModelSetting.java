package fr.kawamind.infrastructure.persistence.settings;

import fr.kawamind.domain.port.ExplorationModelSetting;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import java.util.List;
import java.util.Optional;

/** Colonne {@code copilot_settings.exploration_model} (migration V37, research R11). */
@ApplicationScoped
public class SqliteExplorationModelSetting implements ExplorationModelSetting {

    @Inject
    EntityManager em;

    @Override
    @Transactional
    @SuppressWarnings("unchecked")
    public Optional<String> chosen() {
        List<Object> rows = em.createNativeQuery("select exploration_model from copilot_settings where id = 1")
                .getResultList();
        return rows.stream().filter(r -> r != null).map(Object::toString).filter(s -> !s.isBlank()).findFirst();
    }

    @Override
    @Transactional
    public void choose(String modelId) {
        // le pilote SQLite ne sait pas lier un paramètre nul en requête native
        if (modelId == null || modelId.isBlank()) {
            em.createNativeQuery("update copilot_settings set exploration_model = null where id = 1").executeUpdate();
            return;
        }
        em.createNativeQuery("update copilot_settings set exploration_model = ?1 where id = 1")
                .setParameter(1, modelId).executeUpdate();
    }
}
