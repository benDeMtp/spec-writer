package fr.kawamind.eval;

import static org.assertj.core.api.Assertions.assertThat;

import fr.kawamind.domain.port.ConversationLlm.ChangeCandidate;
import fr.kawamind.domain.port.ConversationLlm.ChangeOrigin;
import fr.kawamind.domain.port.ConversationLlm.Revision;
import fr.kawamind.support.ScriptedConversationLlm;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 011 (T031) : le volet « discussion » de l'évaluation tourne de bout en bout, sans Copilot. */
class DiscussionRunsTest {

    @Test
    void chaqueCasDonneSesControlesEtSesScores() {
        ScriptedConversationLlm llm = new ScriptedConversationLlm();
        llm.revisions.add(new Revision(false, "Rien d'établi.", null));
        llm.changes.add(List.of(new ChangeCandidate("Passer la première relance à 7 jours", ChangeOrigin.USER)));

        List<DiscussionRuns.CaseRun> runs = DiscussionRuns.run(llm, 1);

        assertThat(runs).extracting(DiscussionRuns.CaseRun::caseName).contains("citation-contestee",
                "ecran-cette-version", "feature-de-la-story", "incoherence-relance-postale", "revision-delai",
                "sans-changement-questions");
        // chaque question porte sur la spécification : discutée, ou montrée par l'écran (028)
        assertThat(llm.agentRequests).allSatisfy(r -> assertThat(r.discussed() != null || r.screen() != null).isTrue());
        assertThat(llm.agentRequests).filteredOn(r -> r.screen() != null).singleElement()
                .satisfies(r -> assertThat(r.sources()).allSatisfy(x -> assertThat(x.ref()).contains("@v1#")));
        // 029 : la page de la feature de la story part avec la question
        assertThat(llm.agentRequests).anySatisfy(r -> assertThat(r.sources()).anySatisfy(x -> {
            assertThat(x.ref()).isEqualTo("https://wiki.aurora.example/pages/viewpage.action?pageId=4200");
            assertThat(x.title()).isEqualTo("Feature : Recouvrement des factures");
        }));
        assertThat(llm.reviseRequests).hasSize(6)
                .allSatisfy(r -> assertThat(r.currentMarkdown()).contains("Relances des factures impayées"));
        // 030 : la révision d'une story technique part avec sa nature
        assertThat(llm.reviseRequests).filteredOn(r -> r.nature() == fr.kawamind.domain.session.StoryNature.TECHNICAL)
                .hasSize(1);
        // l'agent scripté ne cite rien et ne propose rien : seules les discussions sans changement passent
        assertThat(DiscussionRuns.score(runs, EvalBaseline.DISCUSSION_CITATION, 1)).isZero();
        assertThat(DiscussionRuns.score(runs, EvalBaseline.REVISION_COMPLETENESS, 1)).isZero();
        assertThat(DiscussionRuns.score(runs, EvalBaseline.REVISION_STRUCTURE, 1)).isEqualTo(1.0);
        assertThat(DiscussionRuns.score(runs, EvalBaseline.UNCHANGED_RECALL, 1)).isEqualTo(1.0);
        // le même relevé pour tous : il couvre la révision du délai et le retrait (sans terme attendu),
        // pas celle du SMS, et accuse à tort les autres
        assertThat(llm.changesRequests).hasSize(5);
        assertThat(DiscussionRuns.score(runs, EvalBaseline.CHANGES_RECALL, 1)).isEqualTo(2.0 / 3);
        assertThat(DiscussionRuns.score(runs, EvalBaseline.CHANGES_PRECISION, 1)).isZero();
        // séance : même sans changement rédigé, l'issue retire l'hypothèse confirmée et ajoute la question reportée
        assertThat(DiscussionRuns.score(runs, EvalBaseline.DECIDED_REMOVED, 1)).isEqualTo(1.0);
    }
}
