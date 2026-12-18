package fr.kawamind.infrastructure.persistence.session;

import fr.kawamind.domain.port.StatusMappingRepository;
import fr.kawamind.domain.session.StatusMapping;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Correspondance des statuts d'une story avec les statuts Jira (033, V43). */
@ApplicationScoped
public class SqliteStatusMappingRepository implements StatusMappingRepository {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final TypeReference<List<String>> NAMES = new TypeReference<>() { };

    @Inject
    EntityManager em;

    @Override
    @Transactional
    @SuppressWarnings("unchecked")
    public Optional<StatusMapping> find(UUID projectId) {
        List<Object[]> rows = em.createNativeQuery("select ready, in_progress, implemented from project_status_mapping"
                + " where project_id = ?1").setParameter(1, projectId.toString()).getResultList();
        return rows.stream().findFirst().map(r -> new StatusMapping(JSON.readValue((String) r[0], NAMES),
                JSON.readValue((String) r[1], NAMES), JSON.readValue((String) r[2], NAMES)));
    }

    @Override
    @Transactional
    public void save(UUID projectId, StatusMapping mapping, Instant at) {
        em.createNativeQuery("insert into project_status_mapping (project_id, ready, in_progress, implemented, updated_at)"
                + " values (?1, ?2, ?3, ?4, ?5) on conflict(project_id) do update set ready = excluded.ready,"
                + " in_progress = excluded.in_progress, implemented = excluded.implemented,"
                + " updated_at = excluded.updated_at")
                .setParameter(1, projectId.toString()).setParameter(2, JSON.writeValueAsString(mapping.ready()))
                .setParameter(3, JSON.writeValueAsString(mapping.inProgress()))
                .setParameter(4, JSON.writeValueAsString(mapping.implemented())).setParameter(5, at.toString())
                .executeUpdate();
    }

    @Override
    @Transactional
    public void delete(UUID projectId) {
        em.createNativeQuery("delete from project_status_mapping where project_id = ?1")
                .setParameter(1, projectId.toString()).executeUpdate();
    }
}
