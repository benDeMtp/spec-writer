package fr.kawamind.infrastructure.persistence.exploration;

import fr.kawamind.domain.exploration.Exploration;
import fr.kawamind.domain.exploration.Passage;
import fr.kawamind.domain.port.ExplorationCache;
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

/** Explorations gardées dans {@code document_exploration} (migration V37, research R8). */
@ApplicationScoped
public class SqliteExplorationCache implements ExplorationCache {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final TypeReference<List<Stored>> PASSAGES = new TypeReference<>() {
    };

    /** Passage tel qu'il est enregistré. */
    record Stored(int section, String title, String text) {
    }

    @Inject
    EntityManager em;

    @Override
    @Transactional
    @SuppressWarnings("unchecked")
    public Optional<Kept> find(Key key) {
        List<Object[]> rows = em.createNativeQuery("""
                select passages, discarded, corrected_anchors, overflow, created_at from document_exploration
                where project_id = ?1 and document_ref = ?2 and content_hash = ?3 and request_hash = ?4
                  and model = ?5 and prompt_fingerprint = ?6""")
                .setParameter(1, key.projectId().toString()).setParameter(2, key.ref())
                .setParameter(3, key.contentHash()).setParameter(4, key.requestHash()).setParameter(5, key.model())
                .setParameter(6, key.promptFingerprint()).getResultList();
        return rows.stream().findFirst().map(r -> {
            List<Passage> passages = JSON.readValue((String) r[0], PASSAGES).stream()
                    .map(s -> new Passage(s.section(), s.title(), s.text())).toList();
            String title = passages.isEmpty() ? null : documentTitle(passages.getFirst().sectionTitle());
            Exploration e = new Exploration(key.ref(), title, key.model(), null,
                    passages.isEmpty() ? Exploration.Outcome.NOTHING : Exploration.Outcome.EXPLORED, passages,
                    ((Number) r[1]).intValue(), ((Number) r[2]).intValue(), ((Number) r[3]).intValue(), false, null,
                    null);
            return new Kept(e, Instant.parse((String) r[4]));
        });
    }

    @Override
    @Transactional
    public void save(Key key, Exploration exploration, Instant at) {
        String passages = JSON.writeValueAsString(exploration.passages().stream()
                .map(p -> new Stored(p.section(), p.sectionTitle(), p.text())).toList());
        em.createNativeQuery("""
                insert into document_exploration (id, project_id, document_ref, content_hash, request_hash, model,
                  prompt_fingerprint, passages, discarded, corrected_anchors, overflow, created_at)
                values (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12)
                on conflict (project_id, document_ref, content_hash, request_hash, model, prompt_fingerprint)
                do update set passages = excluded.passages, discarded = excluded.discarded,
                  corrected_anchors = excluded.corrected_anchors, overflow = excluded.overflow,
                  created_at = excluded.created_at""")
                .setParameter(1, id(key)).setParameter(2, key.projectId().toString())
                .setParameter(3, key.ref()).setParameter(4, key.contentHash()).setParameter(5, key.requestHash())
                .setParameter(6, key.model()).setParameter(7, key.promptFingerprint()).setParameter(8, passages)
                .setParameter(9, exploration.discarded()).setParameter(10, exploration.corrected())
                .setParameter(11, exploration.overflow()).setParameter(12, at.toString()).executeUpdate();
        em.createNativeQuery("""
                delete from document_exploration where project_id = ?1 and id not in (
                  select id from document_exploration where project_id = ?1 order by created_at desc limit ?2)""")
                .setParameter(1, key.projectId().toString()).setParameter(2, MAX_PER_PROJECT).executeUpdate();
    }

    /** Identifiant tiré de la clé, unique comme elle (pas d'aléa hors de la plate-forme). */
    static String id(Key key) {
        return UUID.nameUUIDFromBytes(String.join("|", key.projectId().toString(), key.ref(), key.contentHash(),
                key.requestHash(), key.model(), key.promptFingerprint()).getBytes(java.nio.charset.StandardCharsets.UTF_8))
                .toString();
    }

    /** Titre du document d'après celui d'une section (« Titre — Partie »). */
    private static String documentTitle(String sectionTitle) {
        int dash = sectionTitle.indexOf(" — ");
        return dash > 0 ? sectionTitle.substring(0, dash) : sectionTitle;
    }
}
