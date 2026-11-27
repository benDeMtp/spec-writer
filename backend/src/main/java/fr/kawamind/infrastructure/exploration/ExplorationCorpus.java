package fr.kawamind.infrastructure.exploration;

import fr.kawamind.application.exploration.QualificationScoring;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Corpus de qualification lu dans le classpath (025, research.md R13, R14) : {@code corpus.json} et
 * les documents qu'il cite, générés par {@code ci/gen-exploration-corpus.py}.
 */
public final class ExplorationCorpus {

    /** Corpus embarqué de la qualification locale. */
    public static final String LOCAL = "exploration/local-corpus";

    private static final JsonMapper JSON = JsonMapper.builder().build();

    record Entry(String id, String title, String document, String demand, List<QualificationScoring.Fact> facts) {
    }

    private static volatile List<QualificationScoring.Case> local;

    private ExplorationCorpus() {
    }

    /**
     * Corpus de la qualification locale, lu une fois ; réduit en E2E par
     * {@code specwriter.exploration.local-corpus} (025, R14).
     */
    public static List<QualificationScoring.Case> local() {
        List<QualificationScoring.Case> cases = local;
        if (cases == null) {
            String base = org.eclipse.microprofile.config.ConfigProvider.getConfig()
                    .getOptionalValue("specwriter.exploration.local-corpus", String.class)
                    .filter(v -> !v.isBlank()).orElse(LOCAL);
            cases = load(base);
            local = cases;
        }
        return cases;
    }

    public static List<QualificationScoring.Case> load(String base) {
        List<Entry> entries = JSON.readValue(read(base + "/corpus.json"), new TypeReference<List<Entry>>() {
        });
        return entries.stream().map(e -> new QualificationScoring.Case(e.id(), e.title(),
                read(base + "/" + e.document()), e.demand(), e.facts())).toList();
    }

    private static String read(String resource) {
        try (InputStream in = Thread.currentThread().getContextClassLoader().getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("corpus absent : " + resource);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
