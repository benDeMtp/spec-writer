package fr.kawamind.eval;

import static org.assertj.core.api.Assertions.assertThat;

import fr.kawamind.application.sprint.CurrentSprint;
import fr.kawamind.domain.session.StoryProgress.NextAction;
import fr.kawamind.domain.session.StoryProgress.StoryStage;
import fr.kawamind.domain.sprint.SprintRank;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** T042 (031, US3) : le sprint fictif du jeu conversationnel, donné à l'agent par l'évaluation (sans Copilot). */
class ConversationRunsTest {

    @Test
    void leSprintDuJeuEstLuAvecSesTicketsDansLOrdreDesRangs() {
        CurrentSprint.View view = ConversationRuns.sprint(JsonMapper.builder().build()
                .readTree(EvalRuns.read(ConversationRuns.CASES)));

        assertThat(view.outcome()).isEqualTo(CurrentSprint.Availability.AVAILABLE);
        CurrentSprint.Group group = view.sprints().getFirst();
        assertThat(group.sprint().name()).isEqualTo("Sprint 12");
        assertThat(group.items()).extracting(i -> i.issue().key()).containsExactly("AUR-51", "AUR-52", "AUR-53",
                "AUR-54");
        assertThat(group.items().getFirst().issue().sessionId()).isNull();
        assertThat(group.items().getFirst().rank()).isEqualTo(SprintRank.TO_IMPORT);
        assertThat(group.items().get(1).progress().stage()).isEqualTo(StoryStage.NOT_WRITTEN);
        assertThat(group.items().get(1).progress().nextAction()).isEqualTo(NextAction.WRITE);
        assertThat(group.items().getLast().rank()).isEqualTo(SprintRank.DONE);
    }

    @Test
    void lesCasDuSprintAttendentLesTicketsQueSeulLeSprintDonne() {
        String cases = EvalRuns.read(ConversationRuns.CASES);
        assertThat(cases).contains("\"sprint-a-rediger\"").contains("\"sprint-a-importer\"");
        // aucun ticket du sprint dans le corpus : seule la lecture du sprint les fait citer
        assertThat(cases.substring(cases.indexOf("\"corpus\""), cases.indexOf("\"cases\""))).doesNotContain("AUR-51")
                .doesNotContain("AUR-52");
    }
}
