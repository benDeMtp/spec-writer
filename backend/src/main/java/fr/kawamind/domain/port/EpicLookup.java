package fr.kawamind.domain.port;

import fr.kawamind.domain.jira.JiraEndpoint;
import java.util.List;
import java.util.Optional;

/**
 * Lecture de l'Epic d'un ticket et de ses liens vers Confluence (029, R1, R2), en lecture seule et
 * ticket par ticket : l'Epic peut être dans un autre projet Jira, qui n'est jamais indexé.
 * Les erreurs de Jira sont des {@link fr.kawamind.domain.jira.IssueTrackerException}.
 */
public interface EpicLookup {

    /**
     * L'Epic du ticket : son lien d'Epic (« Epic Link »), sinon son parent s'il est un Epic ; pour
     * une sous-tâche, ceux de son ticket parent. Vide si le ticket n'a pas d'Epic.
     */
    Optional<String> epicKeyOf(JiraEndpoint endpoint, String issueKey);

    /** L'Epic lui-même : titre et description (texte wiki). */
    Epic epic(JiraEndpoint endpoint, String epicKey);

    /** Adresses des liens distants de l'Epic, dans leur ordre. */
    List<String> remoteLinks(JiraEndpoint endpoint, String epicKey);

    record Epic(String key, String summary, String description) {
    }
}
