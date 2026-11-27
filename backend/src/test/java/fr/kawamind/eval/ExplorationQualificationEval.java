package fr.kawamind.eval;

import static org.assertj.core.api.Assertions.assertThat;

import fr.kawamind.application.exploration.QualificationScoring;
import fr.kawamind.domain.exploration.Qualification;
import fr.kawamind.domain.port.ExplorationLlm;
import fr.kawamind.domain.port.ModelCapacities;
import fr.kawamind.infrastructure.exploration.ExplorationCorpus;
import fr.kawamind.infrastructure.llm.ExplorationPrompt;
import jakarta.inject.Inject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/**
 * 025 (T032, research.md R13) : qualification d'un modèle pour l'exploration, sur le corpus du
 * mainteneur. Vrai Copilot, lancée à la main par {@code ci/qualify-exploration.sh <modèle>} ; le
 * résultat est écrit dans {@code target/exploration-qualification.json}.
 */
@Tag("eval")
@io.quarkus.test.junit.QuarkusTest
@io.quarkus.test.junit.TestProfile(EvalProfile.class)
class ExplorationQualificationEval {

    @Inject
    ExplorationLlm llm;
    @Inject
    ModelCapacities capacities;

    @Test
    void qualifierLeModele() throws IOException {
        String model = System.getProperty("specwriter.exploration.model");
        // l'évaluation de la génération (-Peval) ne qualifie aucun modèle : seul le script le fait
        org.junit.jupiter.api.Assumptions.assumeTrue(model != null && !model.isBlank(),
                "-Dspecwriter.exploration.model=<identifiant> (ci/qualify-exploration.sh)");
        Integer tokens = capacities.all().stream().filter(c -> c.id().equals(model)).findFirst()
                .map(c -> c.promptTokens()).orElse(null);
        int window = tokens == null ? 76_000 : Math.max(76_000, tokens * 3 - 20_000);
        List<QualificationScoring.Case> corpus = ExplorationCorpus.load("eval/exploration");
        List<QualificationScoring.Scored> scored = new ArrayList<>();
        for (QualificationScoring.Case c : corpus) {
            scored.add(QualificationScoring.score(llm, model, window, c));
        }
        Qualification q = QualificationScoring.qualification(model, scored, Instant.now(),
                ExplorationPrompt.fingerprint(), Qualification.Origin.SHIPPED);
        Path out = Path.of("target", "exploration-qualification.json");
        Files.createDirectories(out.getParent());
        Files.writeString(out, JsonMapper.builder().build().writerWithDefaultPrettyPrinter().writeValueAsString(
                Map.of("model", q.model(), "recall", q.recall(), "fidelity", q.fidelity(), "anchors", q.anchors(),
                        "inventions", q.inventions(), "cases", q.cases(), "missed", q.missed(),
                        "date", q.date().toString(), "fingerprint", q.fingerprint(),
                        "verdict", q.verdict(q.fingerprint()).name())));
        assertThat(q.cases()).isEqualTo(corpus.size());
    }
}
