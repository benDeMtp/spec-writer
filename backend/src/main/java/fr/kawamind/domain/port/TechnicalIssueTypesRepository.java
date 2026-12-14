package fr.kawamind.domain.port;

import fr.kawamind.domain.project.TechnicalIssueTypes;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Réglage des types de ticket Jira techniques d'un projet (030, V41 {@code project_technical_issue_type}). */
public interface TechnicalIssueTypesRepository {

    Optional<TechnicalIssueTypes> find(UUID projectId);

    void save(UUID projectId, TechnicalIssueTypes types, Instant at);
}
