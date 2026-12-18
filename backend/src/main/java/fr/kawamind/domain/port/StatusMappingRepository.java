package fr.kawamind.domain.port;

import fr.kawamind.domain.session.StatusMapping;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Correspondance des statuts d'une story avec les statuts Jira, par projet (033, V43). */
public interface StatusMappingRepository {

    Optional<StatusMapping> find(UUID projectId);

    void save(UUID projectId, StatusMapping mapping, Instant at);

    void delete(UUID projectId);
}
