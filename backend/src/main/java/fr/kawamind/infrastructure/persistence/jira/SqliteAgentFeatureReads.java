package fr.kawamind.infrastructure.persistence.jira;

import fr.kawamind.domain.agent.AgentFeatureRead;
import fr.kawamind.domain.port.AgentFeatureReads;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** {@code agent_feature_read} (migration V45, 035). */
@ApplicationScoped
public class SqliteAgentFeatureReads implements AgentFeatureReads {

    @Inject
    EntityManager em;

    @Override
    @Transactional
    @SuppressWarnings("unchecked")
    public Optional<AgentFeatureRead> find(String connection, String issueKey) {
        List<Object[]> rows = em.createNativeQuery("""
                select connection, issue_key, ticket_text, read_at from agent_feature_read
                where connection = ?1 and issue_key = ?2""")
                .setParameter(1, connection).setParameter(2, issueKey).getResultList();
        return rows.stream().findFirst().map(r -> new AgentFeatureRead((String) r[0], (String) r[1], (String) r[2],
                Instant.parse((String) r[3])));
    }

    @Override
    @Transactional
    public void save(AgentFeatureRead read) {
        em.createNativeQuery("""
                insert into agent_feature_read (connection, issue_key, ticket_text, read_at) values (?1, ?2, ?3, ?4)
                on conflict (connection, issue_key) do update set ticket_text = excluded.ticket_text,
                read_at = excluded.read_at""")
                .setParameter(1, read.connection()).setParameter(2, read.issueKey())
                .setParameter(3, read.ticketText()).setParameter(4, read.readAt().toString()).executeUpdate();
    }

    @Override
    @Transactional
    @SuppressWarnings("unchecked")
    public Set<String> readSince(Instant since) {
        List<String> rows = em.createNativeQuery("select distinct issue_key from agent_feature_read where read_at >= ?1")
                .setParameter(1, since.toString()).getResultList();
        return new HashSet<>(rows);
    }

    @Override
    @Transactional
    public void purgeBefore(Instant before) {
        em.createNativeQuery("delete from agent_feature_read where read_at < ?1").setParameter(1, before.toString())
                .executeUpdate();
    }
}
