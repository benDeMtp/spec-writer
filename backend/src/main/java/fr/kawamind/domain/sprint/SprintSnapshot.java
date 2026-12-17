package fr.kawamind.domain.sprint;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * État des sprints d'un projet à une lecture réussie (031, data-model).
 *
 * @param members clés des tickets du projet par identifiant de sprint
 */
public record SprintSnapshot(SprintOutcome outcome, List<Sprint> sprints, Map<Long, Set<String>> members,
        Instant readAt) {

    /** Ordre d'affichage : le sprint qui finit le plus tôt d'abord, sans date de fin en dernier. */
    public static final Comparator<Sprint> BY_END = Comparator
            .comparing(Sprint::endAt, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparingLong(Sprint::id);

    public SprintSnapshot {
        Objects.requireNonNull(outcome, "outcome");
        Objects.requireNonNull(readAt, "readAt");
        boolean available = outcome == SprintOutcome.AVAILABLE;
        sprints = available && sprints != null ? sprints.stream().sorted(BY_END).toList() : List.of();
        members = available && members != null
                ? members.entrySet().stream().collect(Collectors.toUnmodifiableMap(Map.Entry::getKey,
                        e -> Set.copyOf(e.getValue())))
                : Map.of();
    }

    /** Sprint actif qui contient le ticket ; s'il y en a plusieurs, celui qui finit le plus tôt. */
    public Optional<Sprint> sprintOf(String key) {
        return sprints.stream().filter(s -> members.getOrDefault(s.id(), Set.of()).contains(key)).findFirst();
    }
}
