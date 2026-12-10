package fr.kawamind.domain.jira;

import java.time.Instant;

/**
 * Ticket Jira lu pour l'affichage, l'import ou la détection de conflit. {@code description} est en wiki
 * markup ; {@code issueType} : nom du type de ticket, nul s'il n'est pas lu (030, R10).
 */
public record JiraIssue(String key, String summary, String description, Instant updated, String issueType) {

    public JiraIssue(String key, String summary, String description, Instant updated) {
        this(key, summary, description, updated, null);
    }
}
