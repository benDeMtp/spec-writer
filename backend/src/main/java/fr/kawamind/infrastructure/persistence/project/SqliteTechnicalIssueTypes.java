package fr.kawamind.infrastructure.persistence.project;

import fr.kawamind.domain.port.TechnicalIssueTypesRepository;
import fr.kawamind.domain.project.TechnicalIssueTypes;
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

/** Types de ticket Jira techniques d'un projet (030, V41). */
@ApplicationScoped
public class SqliteTechnicalIssueTypes implements TechnicalIssueTypesRepository {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Inject
    EntityManager em;

    @Override
    @Transactional
    @SuppressWarnings("unchecked")
    public Optional<TechnicalIssueTypes> find(UUID projectId) {
        List<String> rows = em.createNativeQuery("select issue_types from project_technical_issue_type"
                + " where project_id = ?1").setParameter(1, projectId.toString()).getResultList();
        return rows.stream().findFirst()
                .map(r -> new TechnicalIssueTypes(JSON.readValue(r, new TypeReference<List<String>>() { })));
    }

    @Override
    @Transactional
    public void save(UUID projectId, TechnicalIssueTypes types, Instant at) {
        em.createNativeQuery("insert into project_technical_issue_type (project_id, issue_types, updated_at)"
                + " values (?1, ?2, ?3) on conflict(project_id) do update set issue_types = excluded.issue_types,"
                + " updated_at = excluded.updated_at")
                .setParameter(1, projectId.toString()).setParameter(2, JSON.writeValueAsString(types.issueTypes()))
                .setParameter(3, at.toString()).executeUpdate();
    }
}
