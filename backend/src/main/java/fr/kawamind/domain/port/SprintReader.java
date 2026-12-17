package fr.kawamind.domain.port;

import fr.kawamind.domain.jira.IssueTrackerException;
import fr.kawamind.domain.jira.JiraEndpoint;
import fr.kawamind.domain.sprint.SprintSnapshot;

/** Lecture des sprints actifs d'un projet Jira (031, research R1, R3). */
public interface SprintReader {

    /**
     * Sprints actifs du projet et clés de leurs tickets du projet.
     *
     * @throws IssueTrackerException si Jira ne répond pas ou répond en erreur (hors 404 et 403,
     *                               qui sont des résultats)
     */
    SprintSnapshot read(JiraEndpoint endpoint, String projectKey);
}
