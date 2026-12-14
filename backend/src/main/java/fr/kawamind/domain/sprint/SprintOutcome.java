package fr.kawamind.domain.sprint;

/** Résultat de la lecture des sprints d'un projet (031, research R3). */
public enum SprintOutcome {
    /** Le projet a au moins un tableau Scrum ; ses sprints actifs sont connus (peut-être aucun). */
    AVAILABLE,
    /** Jira ne gère pas les sprints (pas de Jira Software). */
    NO_AGILE,
    /** Le projet n'a pas de tableau Scrum, ou le jeton n'y a pas accès. */
    NO_BOARD
}
