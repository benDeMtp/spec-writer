package fr.kawamind.support;

import fr.kawamind.domain.port.ProjectSprints;
import fr.kawamind.domain.sprint.SprintSnapshot;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** État des sprints en mémoire (031). */
public class InMemoryProjectSprints implements ProjectSprints {

    public final Map<UUID, SprintSnapshot> snapshots = new HashMap<>();
    public int replaced;

    @Override
    public void replace(UUID projectId, SprintSnapshot snapshot) {
        replaced++;
        snapshots.put(projectId, snapshot);
    }

    @Override
    public Optional<SprintSnapshot> current(UUID projectId) {
        return Optional.ofNullable(snapshots.get(projectId));
    }
}
