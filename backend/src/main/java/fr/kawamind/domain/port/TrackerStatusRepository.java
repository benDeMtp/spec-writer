package fr.kawamind.domain.port;

import fr.kawamind.domain.session.TrackerStatus;
import java.util.Optional;
import java.util.UUID;

/** Dernier statut lu du ticket d'une story liée (033, V43). */
public interface TrackerStatusRepository {

    Optional<TrackerStatus> find(UUID sessionId);

    void save(UUID sessionId, TrackerStatus status);

    void delete(UUID sessionId);
}
