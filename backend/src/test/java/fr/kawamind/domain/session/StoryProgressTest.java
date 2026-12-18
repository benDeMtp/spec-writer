package fr.kawamind.domain.session;

import static org.assertj.core.api.Assertions.assertThat;

import fr.kawamind.domain.jira.LinkedJiraTicket.SyncState;
import fr.kawamind.domain.session.StoryProgress.NextAction;
import fr.kawamind.domain.session.StoryProgress.StoryStage;
import org.junit.jupiter.api.Test;

/** Étape et action suivante d'une story (027, data-model.md), dans l'ordre de priorité. */
class StoryProgressTest {

    static StoryProgress of(SessionState state, int version, SyncState sync, boolean changed, boolean lost,
            ImplementationStatus impl, boolean readable) {
        return StoryProgress.of(state, version, sync, changed, lost, impl, readable);
    }

    static void expect(StoryProgress p, StoryStage stage, NextAction action) {
        assertThat(p.stage()).isEqualTo(stage);
        assertThat(p.nextAction()).isEqualTo(action);
    }

    @Test
    void illisible() {
        expect(of(null, 0, null, false, false, ImplementationStatus.DRAFT, false), StoryStage.DAMAGED, NextAction.NONE);
    }

    @Test
    void implementeePasseAvantToutLeReste() {
        expect(of(SessionState.GENERATED, 2, SyncState.LOCAL_AHEAD, false, true, ImplementationStatus.IMPLEMENTED, true),
                StoryStage.DONE, NextAction.OPEN);
    }

    @Test
    void lienPerdu() {
        expect(of(SessionState.GENERATED, 1, null, false, true, ImplementationStatus.READY, true),
                StoryStage.JIRA_LINK_LOST, NextAction.OPEN);
    }

    @Test
    void sansVersionTicketModifie() {
        expect(of(SessionState.READY_TO_GENERATE, 0, SyncState.IN_SYNC, true, false, ImplementationStatus.DRAFT, true),
                StoryStage.TICKET_CHANGED, NextAction.REFRESH_TICKET);
    }

    @Test
    void sansVersionEnQuestionnaire() {
        expect(of(SessionState.QUESTIONING, 0, SyncState.IN_SYNC, false, false, ImplementationStatus.DRAFT, true),
                StoryStage.QUESTIONING, NextAction.ANSWER);
        expect(of(SessionState.QUESTIONING, 0, null, false, false, ImplementationStatus.DRAFT, true),
                StoryStage.QUESTIONING, NextAction.ANSWER);
    }

    @Test
    void sansVersionLieeNonRedigee() {
        expect(of(SessionState.READY_TO_GENERATE, 0, SyncState.IN_SYNC, false, false, ImplementationStatus.DRAFT, true),
                StoryStage.NOT_WRITTEN, NextAction.WRITE);
    }

    @Test
    void sansVersionPreteAGenerer() {
        expect(of(SessionState.READY_TO_GENERATE, 0, null, false, false, ImplementationStatus.DRAFT, true),
                StoryStage.READY_TO_GENERATE, NextAction.GENERATE);
    }

    /** T013 (035, R8) : ticket surveillé modifié dans Jira sur une story rédigée. */
    @Test
    void redigeeTicketModifie() {
        expect(of(SessionState.GENERATED, 2, SyncState.IN_SYNC, true, false, ImplementationStatus.IN_PROGRESS, true),
                StoryStage.TICKET_CHANGED, NextAction.REFRESH_TICKET);
        expect(of(SessionState.GENERATED, 2, SyncState.LOCAL_AHEAD, true, false, ImplementationStatus.READY, true),
                StoryStage.JIRA_CONFLICT, NextAction.RESOLVE_CONFLICT);
    }

    @Test
    void conflitAvecJira() {
        expect(of(SessionState.GENERATED, 2, SyncState.CONFLICT, false, false, ImplementationStatus.READY, true),
                StoryStage.JIRA_CONFLICT, NextAction.RESOLVE_CONFLICT);
    }

    @Test
    void modificationsAEnvoyer() {
        expect(of(SessionState.GENERATED, 2, SyncState.LOCAL_AHEAD, false, false, ImplementationStatus.IN_PROGRESS, true),
                StoryStage.CHANGES_TO_SEND, NextAction.SEND_TO_JIRA);
    }

    @Test
    void implementationEnCoursPuisPrete() {
        expect(of(SessionState.GENERATED, 1, SyncState.IN_SYNC, false, false, ImplementationStatus.IN_PROGRESS, true),
                StoryStage.IN_PROGRESS, NextAction.FOLLOW_TASKS);
        expect(of(SessionState.GENERATED, 1, null, false, false, ImplementationStatus.READY, true),
                StoryStage.READY_TO_IMPLEMENT, NextAction.FOLLOW_TASKS);
    }

    @Test
    void redigee() {
        expect(of(SessionState.GENERATED, 1, null, false, false, ImplementationStatus.DRAFT, true),
                StoryStage.WRITTEN, NextAction.REVIEW);
    }

    @Test
    void enCoursSaufTermineeOuIllisible() {
        assertThat(of(SessionState.GENERATED, 1, null, false, false, ImplementationStatus.DRAFT, true).inProgress()).isTrue();
        assertThat(of(SessionState.GENERATED, 1, null, false, false, ImplementationStatus.IMPLEMENTED, true).inProgress())
                .isFalse();
        assertThat(of(null, 0, null, false, false, ImplementationStatus.DRAFT, false).inProgress()).isFalse();
    }
}
