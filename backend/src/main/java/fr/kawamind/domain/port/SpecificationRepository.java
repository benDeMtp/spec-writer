package fr.kawamind.domain.port;

import fr.kawamind.domain.specification.SpecificationVersion;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Versions de spécification, jamais modifiées (FR-018). */
public interface SpecificationRepository {

    void save(SpecificationVersion version);

    Optional<SpecificationVersion> find(UUID sessionId, int number);

    /** Version existante aux mêmes entrées (FR-014). */
    Optional<SpecificationVersion> findByFingerprint(UUID sessionId, String fingerprint);

    /** Par numéro croissant. */
    List<SpecificationVersion> list(UUID sessionId);

    void deleteAll(UUID sessionId);

    /** Supprime une version ; les numéros des autres ne changent pas (FR-014). */
    void delete(UUID sessionId, int number);

    /** 0 si la session n'a pas encore de version. */
    int lastNumber(UUID sessionId);

    /** Dernière version d'une session : son numéro et sa date de création (027). */
    record Latest(int number, Instant createdAt) {
    }

    /** Dernière version de chacune des sessions données ; une session sans version est absente (027). */
    default Map<UUID, Latest> latest(Collection<UUID> sessionIds) {
        Map<UUID, Latest> out = new HashMap<>();
        for (UUID id : sessionIds) {
            list(id).stream().max(Comparator.comparingInt(SpecificationVersion::number))
                    .ifPresent(v -> out.put(id, new Latest(v.number(), v.createdAt())));
        }
        return out;
    }

    /**
     * Numéro de la prochaine version : jamais un numéro déjà attribué, même supprimé (research.md R8).
     */
    int nextNumber(UUID sessionId);

    /**
     * Conversation dont vient une version d'origine {@code DISCUSSION} (011) ; vide si la version n'en
     * vient pas, ou si la conversation a été supprimée.
     */
    Optional<UUID> discussionOf(UUID versionId);

    /** Rattache une version d'origine {@code DISCUSSION} à sa conversation. */
    void linkDiscussion(UUID versionId, UUID conversationId);
}
