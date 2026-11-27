package fr.kawamind.domain.port;

import fr.kawamind.domain.exploration.Exploration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Explorations réussies gardées sur le poste (025, research.md R8) : réutilisées à document,
 * demande, modèle et consigne identiques. 200 au plus par projet, les plus anciennes retirées.
 */
public interface ExplorationCache {

    int MAX_PER_PROJECT = 200;

    record Key(UUID projectId, String ref, String contentHash, String requestHash, String model,
            String promptFingerprint) {
    }

    /** L'exploration gardée et sa date. */
    record Kept(Exploration exploration, Instant at) {
    }

    Optional<Kept> find(Key key);

    void save(Key key, Exploration exploration, Instant at);
}
