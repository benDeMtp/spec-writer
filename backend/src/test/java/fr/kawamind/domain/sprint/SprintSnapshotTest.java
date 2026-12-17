package fr.kawamind.domain.sprint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** T003 (031, data-model) : sprint actif et état des sprints d'un projet. */
class SprintSnapshotTest {

    static final Instant T0 = Instant.parse("2026-12-14T08:00:00Z");

    static Sprint sprint(long id, String end) {
        return new Sprint(id, 7, "Sprint " + id, null, end == null ? null : Instant.parse(end));
    }

    @Test
    void unSprintANomEtDatesFacultatives() {
        assertThat(sprint(1, null).endAt()).isNull();
        assertThatThrownBy(() -> new Sprint(1, 7, " ", null, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Sprint(1, 7, null, null, null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void sansSprintsLisiblesLaListeEstVide() {
        SprintSnapshot none = new SprintSnapshot(SprintOutcome.NO_AGILE, List.of(sprint(1, null)),
                Map.of(1L, Set.of("A-1")), T0);
        assertThat(none.sprints()).isEmpty();
        assertThat(none.members()).isEmpty();
        assertThat(none.sprintOf("A-1")).isEmpty();
    }

    @Test
    void lesAppartenancesSontCopiees() {
        Set<String> keys = new HashSet<>(Set.of("A-1"));
        Map<Long, Set<String>> members = new HashMap<>(Map.of(1L, keys));
        SprintSnapshot s = new SprintSnapshot(SprintOutcome.AVAILABLE, List.of(sprint(1, null)), members, T0);
        keys.add("A-2");
        members.put(2L, Set.of("A-3"));
        assertThat(s.members()).containsOnlyKeys(1L);
        assertThat(s.members().get(1L)).containsExactly("A-1");
    }

    @Test
    void unTicketDeDeuxSprintsPrendCeluiQuiFinitLePlusTot() {
        SprintSnapshot s = new SprintSnapshot(SprintOutcome.AVAILABLE,
                List.of(sprint(1, null), sprint(2, "2026-12-20T00:00:00Z"), sprint(3, "2026-12-18T00:00:00Z")),
                Map.of(1L, Set.of("A-1", "A-2"), 2L, Set.of("A-1", "A-3"), 3L, Set.of("A-3")), T0);
        assertThat(s.sprintOf("A-1")).map(Sprint::id).contains(2L);
        assertThat(s.sprintOf("A-2")).map(Sprint::id).contains(1L);
        assertThat(s.sprintOf("A-3")).map(Sprint::id).contains(3L);
        assertThat(s.sprintOf("A-9")).isEmpty();
    }
}
