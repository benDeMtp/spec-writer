package fr.kawamind.support;

import fr.kawamind.domain.port.TechnicalIssueTypesRepository;
import fr.kawamind.domain.project.TechnicalIssueTypes;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public class InMemoryTechnicalIssueTypes implements TechnicalIssueTypesRepository {

    final Map<UUID, TechnicalIssueTypes> byProject = new HashMap<>();

    @Override
    public Optional<TechnicalIssueTypes> find(UUID projectId) {
        return Optional.ofNullable(byProject.get(projectId));
    }

    @Override
    public void save(UUID projectId, TechnicalIssueTypes types, Instant at) {
        byProject.put(projectId, types);
    }
}
