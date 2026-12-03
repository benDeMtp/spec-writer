package fr.kawamind.infrastructure.persistence.feature;

import fr.kawamind.domain.feature.FeatureMode;
import fr.kawamind.domain.feature.FeaturePageRef;
import fr.kawamind.domain.feature.FeatureReason;
import fr.kawamind.domain.feature.FeatureState;
import fr.kawamind.domain.feature.StoryFeature;
import fr.kawamind.domain.port.StoryFeatureRepository;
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

/** Table {@code story_feature} (V40) : une ligne par story dont la feature a été résolue. */
@ApplicationScoped
public class SqliteStoryFeatureRepository implements StoryFeatureRepository {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final TypeReference<List<Candidate>> CANDIDATES = new TypeReference<>() {
    };

    @Inject
    EntityManager em;

    @Override
    @Transactional
    @SuppressWarnings("unchecked")
    public Optional<StoryFeature> find(UUID sessionId) {
        List<Object[]> rows = em.createNativeQuery("""
                select mode, state, reason, epic_key, epic_summary, page_id, page_title, candidates, checked_at
                from story_feature where session_id = ?1""").setParameter(1, sessionId.toString()).getResultList();
        return rows.stream().findFirst().map(r -> new StoryFeature(sessionId, FeatureMode.valueOf((String) r[0]),
                FeatureState.valueOf((String) r[1]), r[2] == null ? null : FeatureReason.valueOf((String) r[2]),
                (String) r[3], (String) r[4], r[5] == null ? null : new FeaturePageRef((String) r[5], (String) r[6]),
                candidates((String) r[7]), Instant.parse((String) r[8])));
    }

    @Override
    @Transactional
    public void save(StoryFeature f) {
        em.createNativeQuery("""
                insert into story_feature (session_id, mode, state, reason, epic_key, epic_summary, page_id,
                    page_title, candidates, checked_at) values (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10)
                on conflict (session_id) do update set mode = excluded.mode, state = excluded.state,
                    reason = excluded.reason, epic_key = excluded.epic_key, epic_summary = excluded.epic_summary,
                    page_id = excluded.page_id, page_title = excluded.page_title, candidates = excluded.candidates,
                    checked_at = excluded.checked_at""")
                .setParameter(1, f.sessionId().toString()).setParameter(2, f.mode().name())
                .setParameter(3, f.state().name()).setParameter(4, f.reason() == null ? null : f.reason().name())
                .setParameter(5, f.epicKey()).setParameter(6, f.epicSummary())
                .setParameter(7, f.page() == null ? null : f.page().pageId())
                .setParameter(8, f.page() == null ? null : f.page().title())
                .setParameter(9, f.candidates().isEmpty() ? null
                        : JSON.writeValueAsString(f.candidates().stream()
                                .map(c -> new Candidate(c.pageId(), c.title())).toList()))
                .setParameter(10, f.checkedAt().toString()).executeUpdate();
    }

    private static List<FeaturePageRef> candidates(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        return JSON.readValue(json, CANDIDATES).stream().map(c -> new FeaturePageRef(c.pageId(), c.title())).toList();
    }

    record Candidate(String pageId, String title) {
    }
}
