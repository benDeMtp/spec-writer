package fr.kawamind.domain.sprint;

import fr.kawamind.domain.session.StoryProgress;

/**
 * Rang d'un ticket du sprint en cours sur l'accueil (031, FR-004, research R6), dans l'ordre
 * d'affichage : ce qui demande une action d'abord, les tickets terminés en dernier.
 */
public enum SprintRank {
    /** Aucune story ne reprend le ticket. */
    TO_IMPORT,
    /** La story n'a pas encore de version. */
    TO_WRITE,
    /** L'action suivante attend l'utilisateur : relire, résoudre un conflit, pousser. */
    ACTION,
    /** Le reste : tâches en cours, story à suivre. */
    FOLLOW,
    /** Ticket terminé dans Jira. */
    DONE;

    /**
     * @param statusCategory catégorie de statut Jira du ticket ({@code new}, {@code indeterminate}, {@code done})
     * @param progress       où en est la story liée ; nul sans story
     */
    public static SprintRank of(String statusCategory, StoryProgress progress) {
        if ("done".equals(statusCategory)) {
            return DONE;
        }
        if (progress == null) {
            return TO_IMPORT;
        }
        return switch (progress.nextAction()) {
            case ANSWER, WRITE, GENERATE, REFRESH_TICKET -> TO_WRITE;
            case REVIEW, RESOLVE_CONFLICT, SEND_TO_JIRA -> ACTION;
            case FOLLOW_TASKS, OPEN, NONE -> FOLLOW;
        };
    }
}
