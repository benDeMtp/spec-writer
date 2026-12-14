package fr.kawamind.infrastructure.persistence.sprint;

import fr.kawamind.domain.port.ProjectSprints;
import fr.kawamind.domain.sprint.Sprint;
import fr.kawamind.domain.sprint.SprintOutcome;
import fr.kawamind.domain.sprint.SprintSnapshot;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Sprints actifs des projets dans {@code project_sprint}, {@code ticket_sprint} et {@code project_sprint_read} (V42). */
@ApplicationScoped
public class SqliteProjectSprints implements ProjectSprints {

    @Inject
    EntityManager em;

    @Override
    @Transactional
    public void replace(UUID projectId, SprintSnapshot snapshot) {
        String id = projectId.toString();
        for (String table : List.of("ticket_sprint", "project_sprint", "project_sprint_read")) {
            em.createNativeQuery("delete from " + table + " where project_id = ?1").setParameter(1, id).executeUpdate();
        }
        em.createNativeQuery("insert into project_sprint_read (project_id, outcome, read_at) values (?1, ?2, ?3)")
                .setParameter(1, id).setParameter(2, snapshot.outcome().name())
                .setParameter(3, snapshot.readAt().toString()).executeUpdate();
        for (Sprint s : snapshot.sprints()) {
            em.createNativeQuery("insert into project_sprint (project_id, sprint_id, board_id, name, start_at, end_at)"
                    + " values (?1, ?2, ?3, ?4, ?5, ?6)").setParameter(1, id).setParameter(2, s.id())
                    .setParameter(3, s.boardId()).setParameter(4, s.name()).setParameter(5, text(s.startAt()))
                    .setParameter(6, text(s.endAt())).executeUpdate();
            for (String key : snapshot.members().getOrDefault(s.id(), Set.of())) {
                em.createNativeQuery("insert or ignore into ticket_sprint (project_id, ticket_key, sprint_id)"
                        + " values (?1, ?2, ?3)").setParameter(1, id).setParameter(2, key).setParameter(3, s.id())
                        .executeUpdate();
            }
        }
    }

    @Override
    @Transactional
    @SuppressWarnings("unchecked")
    public Optional<SprintSnapshot> current(UUID projectId) {
        String id = projectId.toString();
        List<Object[]> read = em.createNativeQuery("select outcome, read_at from project_sprint_read where project_id = ?1")
                .setParameter(1, id).getResultList();
        if (read.isEmpty()) {
            return Optional.empty();
        }
        List<Sprint> sprints = new ArrayList<>();
        for (Object[] row : (List<Object[]>) em.createNativeQuery(
                "select sprint_id, board_id, name, start_at, end_at from project_sprint where project_id = ?1")
                .setParameter(1, id).getResultList()) {
            sprints.add(new Sprint(((Number) row[0]).longValue(), ((Number) row[1]).longValue(), (String) row[2],
                    instant(row[3]), instant(row[4])));
        }
        Map<Long, Set<String>> members = new HashMap<>();
        for (Object[] row : (List<Object[]>) em.createNativeQuery(
                "select sprint_id, ticket_key from ticket_sprint where project_id = ?1").setParameter(1, id)
                .getResultList()) {
            members.computeIfAbsent(((Number) row[0]).longValue(), k -> new HashSet<>()).add((String) row[1]);
        }
        return Optional.of(new SprintSnapshot(SprintOutcome.valueOf((String) read.get(0)[0]), sprints, members,
                Instant.parse((String) read.get(0)[1])));
    }

    private static String text(Instant at) {
        return at == null ? null : at.toString();
    }

    private static Instant instant(Object o) {
        return o == null ? null : Instant.parse(o.toString());
    }
}
