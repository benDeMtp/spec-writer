package fr.kawamind.infrastructure.llm;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** T033 (025) : l'empreinte de l'exploration est la même en Java et dans ci/check-eval.sh. */
class ExplorationPromptTest {

    @Test
    void memeEmpreinteQueLeScriptDeVerification() throws IOException, InterruptedException {
        Process p = new ProcessBuilder("bash", "ci/check-eval.sh", "--exploration-fingerprint")
                .directory(Path.of("..").toFile()).redirectErrorStream(true).start();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
        assertThat(p.waitFor()).isZero();
        assertThat(out).isEqualTo(ExplorationPrompt.fingerprint());
    }
}
