package fr.kawamind.domain.feature;

/** Pourquoi la feature d'une story n'est pas retrouvée ou plus lisible (029, FR-006). */
public enum FeatureReason {
    NO_TICKET,
    NO_EPIC,
    EPIC_UNREADABLE,
    NO_PAGE,
    OTHER_HOST,
    PAGE_UNREADABLE,
    CONFLUENCE_NOT_CONFIGURED,
    JIRA_NOT_CONFIGURED
}
