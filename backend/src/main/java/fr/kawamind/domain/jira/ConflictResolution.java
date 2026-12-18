package fr.kawamind.domain.jira;

/**
 * Choix de l'utilisateur après un conflit (FR-048) : écraser Jira, reprendre la version Jira, ou
 * intégrer soi-même les changements montrés par le diff (035, la fusion par l'IA est retirée).
 */
public enum ConflictResolution {
    OVERWRITE,
    TAKE_JIRA,
    INTEGRATE
}
