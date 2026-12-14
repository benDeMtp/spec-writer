package fr.kawamind.domain.sprint;

import static org.assertj.core.api.Assertions.assertThat;

import fr.kawamind.domain.session.StoryProgress;
import fr.kawamind.domain.session.StoryProgress.NextAction;
import fr.kawamind.domain.session.StoryProgress.StoryStage;
import org.junit.jupiter.api.Test;

/** T012 (031, research R6) : rang d'un ticket du sprint sur l'accueil. */
class SprintRankTest {

    static StoryProgress p(StoryStage stage, NextAction action) {
        return new StoryProgress(stage, action);
    }

    @Test
    void sansStoryLeTicketEstAImporter() {
        assertThat(SprintRank.of("new", null)).isEqualTo(SprintRank.TO_IMPORT);
    }

    @Test
    void uneStoryPasEncoreRedigeeEstARediger() {
        assertThat(SprintRank.of("new", p(StoryStage.NOT_WRITTEN, NextAction.WRITE))).isEqualTo(SprintRank.TO_WRITE);
        assertThat(SprintRank.of("new", p(StoryStage.QUESTIONING, NextAction.ANSWER))).isEqualTo(SprintRank.TO_WRITE);
        assertThat(SprintRank.of("new", p(StoryStage.TICKET_CHANGED, NextAction.REFRESH_TICKET)))
                .isEqualTo(SprintRank.TO_WRITE);
        assertThat(SprintRank.of("new", p(StoryStage.READY_TO_GENERATE, NextAction.GENERATE)))
                .isEqualTo(SprintRank.TO_WRITE);
    }

    @Test
    void uneActionQuiAttendLUtilisateurPasseAvantLeSuivi() {
        assertThat(SprintRank.of("indeterminate", p(StoryStage.WRITTEN, NextAction.REVIEW))).isEqualTo(SprintRank.ACTION);
        assertThat(SprintRank.of("indeterminate", p(StoryStage.JIRA_CONFLICT, NextAction.RESOLVE_CONFLICT)))
                .isEqualTo(SprintRank.ACTION);
        assertThat(SprintRank.of("indeterminate", p(StoryStage.CHANGES_TO_SEND, NextAction.SEND_TO_JIRA)))
                .isEqualTo(SprintRank.ACTION);
        assertThat(SprintRank.of("indeterminate", p(StoryStage.IN_PROGRESS, NextAction.FOLLOW_TASKS)))
                .isEqualTo(SprintRank.FOLLOW);
        assertThat(SprintRank.of("indeterminate", p(StoryStage.JIRA_LINK_LOST, NextAction.OPEN)))
                .isEqualTo(SprintRank.FOLLOW);
    }

    @Test
    void unTicketTermineVaEnFinQuoiQuIlArrive() {
        assertThat(SprintRank.of("done", null)).isEqualTo(SprintRank.DONE);
        assertThat(SprintRank.of("done", p(StoryStage.WRITTEN, NextAction.REVIEW))).isEqualTo(SprintRank.DONE);
        assertThat(SprintRank.values()).containsExactly(SprintRank.TO_IMPORT, SprintRank.TO_WRITE, SprintRank.ACTION,
                SprintRank.FOLLOW, SprintRank.DONE);
    }
}
