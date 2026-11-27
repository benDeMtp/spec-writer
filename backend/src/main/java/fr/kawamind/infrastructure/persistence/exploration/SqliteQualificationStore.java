package fr.kawamind.infrastructure.persistence.exploration;

import fr.kawamind.domain.exploration.Qualification;
import fr.kawamind.domain.port.QualificationStore;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Qualifications livrées dans {@code exploration/qualifications.json} (ou le fichier de
 * {@code specwriter.exploration.qualifications}, pour les E2E) et qualifications locales dans
 * {@code model_qualification} (migration V37, research R12).
 */
@ApplicationScoped
public class SqliteQualificationStore implements QualificationStore {

    private static final Logger LOG = Logger.getLogger(SqliteQualificationStore.class);
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final TypeReference<List<Shipped>> SHIPPED = new TypeReference<>() {
    };
    static final String RESOURCE = "exploration/qualifications.json";

    /** Qualification telle qu'elle est livrée. */
    record Shipped(String model, double recall, double fidelity, double anchors, int inventions, int cases,
            String date, String fingerprint, String corpus) {
    }

    @Inject
    EntityManager em;

    @ConfigProperty(name = "specwriter.exploration.qualifications")
    Optional<String> file;

    @Override
    @Transactional
    @SuppressWarnings("unchecked")
    public List<Qualification> all() {
        List<Qualification> out = new ArrayList<>(shipped());
        List<Object[]> rows = em.createNativeQuery("""
                select model, fingerprint, recall, fidelity, anchors, inventions, cases, missed, qualified_at
                from model_qualification""").getResultList();
        for (Object[] r : rows) {
            List<String> missed = JSON.readValue((String) r[7], new TypeReference<List<String>>() {
            });
            out.add(new Qualification((String) r[0], measure(r[2]), measure(r[3]), measure(r[4]),
                    ((Number) r[5]).intValue(), ((Number) r[6]).intValue(), missed,
                    Instant.parse((String) r[8]), (String) r[1], Qualification.Origin.LOCAL));
        }
        return out;
    }

    @Override
    @Transactional
    public void saveLocal(Qualification q) {
        em.createNativeQuery("""
                insert into model_qualification (model, fingerprint, recall, fidelity, anchors, inventions, cases,
                  missed, qualified_at) values (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9)
                on conflict (model, fingerprint) do update set recall = excluded.recall, fidelity = excluded.fidelity,
                  anchors = excluded.anchors, inventions = excluded.inventions, cases = excluded.cases,
                  missed = excluded.missed, qualified_at = excluded.qualified_at""")
                .setParameter(1, q.model()).setParameter(2, q.fingerprint()).setParameter(3, q.recall())
                .setParameter(4, q.fidelity()).setParameter(5, q.anchors()).setParameter(6, q.inventions())
                .setParameter(7, q.cases()).setParameter(8, JSON.writeValueAsString(q.missed()))
                .setParameter(9, q.date().toString()).executeUpdate();
    }

    /** Mesure lue en base : le pilote peut la rendre en simple précision. */
    private static double measure(Object value) {
        return Math.round(((Number) value).doubleValue() * 10_000) / 10_000.0;
    }

    private List<Qualification> shipped() {
        try (InputStream in = open()) {
            if (in == null) {
                return List.of();
            }
            return JSON.readValue(in, SHIPPED).stream()
                    .map(s -> new Qualification(s.model(), s.recall(), s.fidelity(), s.anchors(), s.inventions(),
                            s.cases(), List.of(), Instant.parse(s.date()), s.fingerprint(),
                            Qualification.Origin.SHIPPED))
                    .toList();
        } catch (IOException | RuntimeException e) {
            LOG.warnf("Qualifications livrées illisibles (%s) : aucune n'est retenue", e.getClass().getSimpleName());
            return List.of();
        }
    }

    private InputStream open() throws IOException {
        if (file.isPresent() && !file.get().isBlank()) {
            return Files.newInputStream(Path.of(file.get()));
        }
        return Thread.currentThread().getContextClassLoader().getResourceAsStream(RESOURCE);
    }
}
