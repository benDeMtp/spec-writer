package fr.kawamind.infrastructure.persistence.feature;

import fr.kawamind.domain.feature.FeaturePage;
import fr.kawamind.domain.port.FeaturePageRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Table {@code feature_page} (V40) : texte lu d'une page de feature, par projet et par page. */
@ApplicationScoped
public class SqliteFeaturePageRepository implements FeaturePageRepository {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final TypeReference<List<Stored>> SECTIONS = new TypeReference<>() {
    };

    @Inject
    EntityManager em;

    @Override
    @Transactional
    @SuppressWarnings("unchecked")
    public Optional<FeaturePage> find(UUID projectId, String pageId) {
        List<Object[]> rows = em.createNativeQuery("""
                select title, version, updated_at, sections, read_at, verified_at
                from feature_page where project_id = ?1 and page_id = ?2""").setParameter(1, projectId.toString())
                .setParameter(2, pageId).getResultList();
        return rows.stream().findFirst().map(r -> new FeaturePage(projectId, pageId, (String) r[0],
                ((Number) r[1]).intValue(), r[2] == null ? null : Instant.parse((String) r[2]),
                JSON.readValue((String) r[3], SECTIONS).stream()
                        .map(s -> new FeaturePage.Section(s.anchor(), s.title(), s.text())).toList(),
                Instant.parse((String) r[4]), Instant.parse((String) r[5])));
    }

    @Override
    @Transactional
    public void save(FeaturePage p) {
        em.createNativeQuery("""
                insert into feature_page (project_id, page_id, title, version, updated_at, sections, read_at,
                    verified_at) values (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8)
                on conflict (project_id, page_id) do update set title = excluded.title, version = excluded.version,
                    updated_at = excluded.updated_at, sections = excluded.sections, read_at = excluded.read_at,
                    verified_at = excluded.verified_at""")
                .setParameter(1, p.projectId().toString()).setParameter(2, p.pageId()).setParameter(3, p.title())
                .setParameter(4, p.version()).setParameter(5, p.updatedAt() == null ? null : p.updatedAt().toString())
                .setParameter(6, JSON.writeValueAsString(p.sections().stream()
                        .map(s -> new Stored(s.anchor(), s.title(), s.text())).toList()))
                .setParameter(7, p.readAt().toString()).setParameter(8, p.verifiedAt().toString()).executeUpdate();
    }

    record Stored(String anchor, String title, String text) {
    }
}
