package fr.kawamind.infrastructure.llm;

import fr.kawamind.domain.exploration.ExplorationFingerprint;
import fr.kawamind.domain.exploration.QualificationThresholds;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

/** Consigne de l'exploration lue dans le jar, et l'empreinte qui en découle (025, research.md R12). */
public final class ExplorationPrompt {

    static final String RESOURCE = "prompts/explore-document.txt";

    private ExplorationPrompt() {
    }

    public static String text() {
        try (InputStream in = Thread.currentThread().getContextClassLoader().getResourceAsStream(RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("consigne absente : " + RESOURCE);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static String fingerprint() {
        return ExplorationFingerprint.of(text(), QualificationThresholds.DEFAULT);
    }
}
