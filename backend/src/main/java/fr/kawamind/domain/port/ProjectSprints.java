package fr.kawamind.domain.port;

import fr.kawamind.domain.sprint.SprintSnapshot;
import java.util.Optional;
import java.util.UUID;

/** État des sprints de chaque projet, remplacé à chaque lecture réussie (031, research R4). */
public interface ProjectSprints {

    void replace(UUID projectId, SprintSnapshot snapshot);

    /** Vide si les sprints du projet n'ont jamais été lus. */
    Optional<SprintSnapshot> current(UUID projectId);
}
