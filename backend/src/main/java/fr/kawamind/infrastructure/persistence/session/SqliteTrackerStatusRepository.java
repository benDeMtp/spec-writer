package fr.kawamind.infrastructure.persistence.session;

import fr.kawamind.domain.port.TrackerStatusRepository;
import fr.kawamind.domain.session.TrackerStatus;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Dernier statut lu du ticket d'une story liée (033, V43). */
@ApplicationScoped
public class SqliteTrackerStatusRepository implements TrackerStatusRepository {

    @Inject
    EntityManager em;

    @Override
    @Transactional
    @SuppressWarnings("unchecked")
    public Optional<TrackerStatus> find(UUID sessionId) {
        List<Object[]> rows = em.createNativeQuery("select issue_key, status, category, read_at from story_tracker_status"
                + " where session_id = ?1").setParameter(1, sessionId.toString()).getResultList();
        return rows.stream().findFirst().map(r -> new TrackerStatus((String) r[0], (String) r[1], (String) r[2],
                Instant.parse((String) r[3])));
    }

    @Override
    @Transactional
    public void save(UUID sessionId, TrackerStatus status) {
        em.createNativeQuery("insert into story_tracker_status (session_id, issue_key, status, category, read_at)"
                + " values (?1, ?2, ?3, ?4, ?5) on conflict(session_id) do update set issue_key = excluded.issue_key,"
                + " status = excluded.status, category = excluded.category, read_at = excluded.read_at")
                .setParameter(1, sessionId.toString()).setParameter(2, status.issueKey())
                .setParameter(3, status.name()).setParameter(4, status.category())
                .setParameter(5, status.readAt().toString()).executeUpdate();
    }

    @Override
    @Transactional
    public void delete(UUID sessionId) {
        em.createNativeQuery("delete from story_tracker_status where session_id = ?1")
                .setParameter(1, sessionId.toString()).executeUpdate();
    }
}
