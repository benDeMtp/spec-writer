package fr.kawamind.support;

import fr.kawamind.domain.port.TrackerStatusRepository;
import fr.kawamind.domain.session.TrackerStatus;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Derniers statuts de tickets lus, en mémoire (033). */
public class InMemoryTrackerStatuses implements TrackerStatusRepository {

    public final Map<UUID, TrackerStatus> statuses = new HashMap<>();

    @Override
    public Optional<TrackerStatus> find(UUID sessionId) {
        return Optional.ofNullable(statuses.get(sessionId));
    }

    @Override
    public void save(UUID sessionId, TrackerStatus status) {
        statuses.put(sessionId, status);
    }

    @Override
    public void delete(UUID sessionId) {
        statuses.remove(sessionId);
    }
}
