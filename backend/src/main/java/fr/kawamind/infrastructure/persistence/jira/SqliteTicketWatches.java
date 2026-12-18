package fr.kawamind.infrastructure.persistence.jira;

import fr.kawamind.domain.jira.TicketWatch;
import fr.kawamind.domain.port.TicketWatchRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** {@code ticket_watch} (migration V45, 035). */
@ApplicationScoped
public class SqliteTicketWatches implements TicketWatchRepository {

    private static final String COLUMNS = "session_id, issue_key, reference_text, reference_updated, jira_text, "
            + "jira_updated, changed_at, checked_at";

    @Inject
    EntityManager em;

    @Override
    @Transactional
    @SuppressWarnings("unchecked")
    public Optional<TicketWatch> find(UUID sessionId) {
        List<Object[]> rows = em.createNativeQuery("select " + COLUMNS + " from ticket_watch where session_id = ?1")
                .setParameter(1, sessionId.toString()).getResultList();
        return rows.stream().findFirst().map(SqliteTicketWatches::watch);
    }

    @Override
    @Transactional
    public void save(TicketWatch w) {
        em.createNativeQuery("insert into ticket_watch (" + COLUMNS + ") values (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8) "
                + "on conflict (session_id) do update set issue_key = excluded.issue_key, "
                + "reference_text = excluded.reference_text, reference_updated = excluded.reference_updated, "
                + "jira_text = excluded.jira_text, jira_updated = excluded.jira_updated, "
                + "changed_at = excluded.changed_at, checked_at = excluded.checked_at")
                .setParameter(1, w.sessionId().toString()).setParameter(2, w.issueKey())
                .setParameter(3, w.referenceText()).setParameter(4, text(w.referenceUpdated()))
                .setParameter(5, w.jiraText()).setParameter(6, text(w.jiraUpdated()))
                .setParameter(7, text(w.changedAt())).setParameter(8, text(w.checkedAt()))
                .executeUpdate();
    }

    @Override
    @Transactional
    @SuppressWarnings("unchecked")
    public List<TicketWatch> all() {
        List<Object[]> rows = em.createNativeQuery("select " + COLUMNS + " from ticket_watch").getResultList();
        return rows.stream().map(SqliteTicketWatches::watch).toList();
    }

    private static TicketWatch watch(Object[] r) {
        return new TicketWatch(UUID.fromString((String) r[0]), (String) r[1], (String) r[2], instant(r[3]),
                (String) r[4], instant(r[5]), instant(r[6]), instant(r[7]));
    }

    static String text(Instant at) {
        return at == null ? null : at.toString();
    }

    static Instant instant(Object value) {
        return value == null ? null : Instant.parse((String) value);
    }
}
