package fr.kawamind.support;

import fr.kawamind.domain.port.StatusMappingRepository;
import fr.kawamind.domain.session.StatusMapping;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Correspondances des statuts en mémoire (033). */
public class InMemoryStatusMappings implements StatusMappingRepository {

    private final Map<UUID, StatusMapping> mappings = new HashMap<>();

    @Override
    public Optional<StatusMapping> find(UUID projectId) {
        return Optional.ofNullable(mappings.get(projectId));
    }

    @Override
    public void save(UUID projectId, StatusMapping mapping, Instant at) {
        mappings.put(projectId, mapping);
    }

    @Override
    public void delete(UUID projectId) {
        mappings.remove(projectId);
    }
}
