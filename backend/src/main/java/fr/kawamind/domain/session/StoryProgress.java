package fr.kawamind.domain.session;

import fr.kawamind.domain.jira.LinkedJiraTicket.SyncState;

/**
 * Où en est une story et ce qu'il reste à faire (027, data-model.md) : une étape et une action
 * suivante, déduites de la session, de ses versions, de son lien Jira et de son implémentation. Les
 * conditions sont lues dans l'ordre : la première qui s'applique l'emporte.
 */
public record StoryProgress(StoryStage stage, NextAction nextAction) {

    /** Étape d'une story, du point de vue de l'utilisateur. */
    public enum StoryStage {
        DAMAGED,
        DONE,
        JIRA_LINK_LOST,
        TICKET_CHANGED,
        QUESTIONING,
        NOT_WRITTEN,
        READY_TO_GENERATE,
        JIRA_CONFLICT,
        CHANGES_TO_SEND,
        IN_PROGRESS,
        READY_TO_IMPLEMENT,
        WRITTEN
    }

    /** L'action qui fait avancer la story. */
    public enum NextAction {
        NONE,
        OPEN,
        REFRESH_TICKET,
        ANSWER,
        WRITE,
        GENERATE,
        RESOLVE_CONFLICT,
        SEND_TO_JIRA,
        FOLLOW_TASKS,
        REVIEW
    }

    /**
     * @param latestVersion numéro de la dernière version, 0 sans version
     * @param sync          état de synchronisation du lien Jira, nul si la story n'est pas liée
     * @param ticketChanged ticket modifié dans Jira depuis l'import (story liée sans version, 026) ou
     *                      depuis le dernier échange (035, surveillance)
     * @param linkLost      ticket lié supprimé dans Jira (024)
     */
    public static StoryProgress of(SessionState state, int latestVersion, SyncState sync, boolean ticketChanged,
            boolean linkLost, ImplementationStatus implementation, boolean readable) {
        if (!readable) {
            return new StoryProgress(StoryStage.DAMAGED, NextAction.NONE);
        }
        if (implementation == ImplementationStatus.IMPLEMENTED) {
            return new StoryProgress(StoryStage.DONE, NextAction.OPEN);
        }
        if (linkLost) {
            return new StoryProgress(StoryStage.JIRA_LINK_LOST, NextAction.OPEN);
        }
        if (latestVersion == 0) {
            return unwritten(state, sync, ticketChanged);
        }
        if (ticketChanged && sync == SyncState.IN_SYNC) {
            return new StoryProgress(StoryStage.TICKET_CHANGED, NextAction.REFRESH_TICKET);
        }
        if (ticketChanged || sync == SyncState.CONFLICT) {
            return new StoryProgress(StoryStage.JIRA_CONFLICT, NextAction.RESOLVE_CONFLICT);
        }
        if (sync == SyncState.LOCAL_AHEAD) {
            return new StoryProgress(StoryStage.CHANGES_TO_SEND, NextAction.SEND_TO_JIRA);
        }
        if (implementation == ImplementationStatus.IN_PROGRESS) {
            return new StoryProgress(StoryStage.IN_PROGRESS, NextAction.FOLLOW_TASKS);
        }
        if (implementation == ImplementationStatus.READY) {
            return new StoryProgress(StoryStage.READY_TO_IMPLEMENT, NextAction.FOLLOW_TASKS);
        }
        return new StoryProgress(StoryStage.WRITTEN, NextAction.REVIEW);
    }

    private static StoryProgress unwritten(SessionState state, SyncState sync, boolean ticketChanged) {
        if (ticketChanged) {
            return new StoryProgress(StoryStage.TICKET_CHANGED, NextAction.REFRESH_TICKET);
        }
        if (state == SessionState.QUESTIONING) {
            return new StoryProgress(StoryStage.QUESTIONING, NextAction.ANSWER);
        }
        return sync != null ? new StoryProgress(StoryStage.NOT_WRITTEN, NextAction.WRITE)
                : new StoryProgress(StoryStage.READY_TO_GENERATE, NextAction.GENERATE);
    }

    /** Une story en cours n'est ni terminée ni illisible. */
    public boolean inProgress() {
        return stage != StoryStage.DONE && stage != StoryStage.DAMAGED;
    }
}
