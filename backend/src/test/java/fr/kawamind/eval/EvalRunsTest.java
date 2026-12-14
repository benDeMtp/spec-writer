package fr.kawamind.eval;

import static org.assertj.core.api.Assertions.assertThat;

import fr.kawamind.domain.session.StoryNature;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 030 (T033, R13) : métrique des stories techniques et scénarios facultatifs. */
class EvalRunsTest {

    static EvalRuns.CaseRun run(int run, StoryNature nature, int useCases, int scenarios, String error) {
        return new EvalRuns.CaseRun("c", run, List.of(), scenarios, List.of(), error, null, 0, 0, nature, useCases);
    }

    @Test
    void sansCasTechniqueLaMetriqueVautUn() {
        assertThat(EvalRuns.technicalScore(List.of(run(1, StoryNature.FUNCTIONAL, 2, 2, null)), 1)).isEqualTo(1.0);
    }

    @Test
    void unUseCaseInventeOuUnEchecFontBaisserLaMetrique() {
        List<EvalRuns.CaseRun> all = List.of(run(1, StoryNature.TECHNICAL, 0, 0, null),
                run(2, StoryNature.TECHNICAL, 1, 0, null), run(2, StoryNature.FUNCTIONAL, 3, 3, null),
                run(3, StoryNature.TECHNICAL, 0, 0, "LLM_INVALID_OUTPUT"));
        assertThat(EvalRuns.technicalScore(all, 3)).isEqualTo(1.0 / 3);
    }

    @Test
    void uneStoryTechniqueSansCasDAcceptationNeCompteAucunScenario() {
        assertThat(run(1, StoryNature.TECHNICAL, 0, 0, null).countedScenarios()).isZero();
        assertThat(run(1, StoryNature.FUNCTIONAL, 0, 0, null).countedScenarios()).isEqualTo(1);
        assertThat(run(1, StoryNature.TECHNICAL, 0, 0, "LLM_INVALID_OUTPUT").countedScenarios()).isEqualTo(1);
    }

    @Test
    void sansFichierNatureLeCasEstFonctionnel(@TempDir Path dir) throws Exception {
        assertThat(EvalRuns.natureOf(dir)).isEqualTo(StoryNature.FUNCTIONAL);
        Files.writeString(dir.resolve("nature"), "TECHNICAL\n");
        assertThat(EvalRuns.natureOf(dir)).isEqualTo(StoryNature.TECHNICAL);
    }
}
