package fr.kawamind.infrastructure.persistence.conversation;

import fr.kawamind.domain.conversation.CitedSource;
import fr.kawamind.domain.knowledge.Provenance;
import fr.kawamind.domain.knowledge.Reliability;
import fr.kawamind.domain.knowledge.SourceOrigin;
import fr.kawamind.domain.conversation.Conversation;
import fr.kawamind.domain.conversation.ConversationMemory;
import fr.kawamind.domain.conversation.ContextTrace;
import fr.kawamind.domain.conversation.ConversationMessage;
import fr.kawamind.domain.conversation.ScreenKind;
import fr.kawamind.domain.conversation.MessageRole;
import fr.kawamind.domain.conversation.MessageState;
import fr.kawamind.domain.conversation.SearchStep;
import fr.kawamind.domain.conversation.SourceKind;
import fr.kawamind.domain.conversation.Thinking;
import fr.kawamind.domain.port.ConversationRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Conversations dans les tables de la migration V18 (010, research.md R6). */
@ApplicationScoped
public class SqliteConversationRepository implements ConversationRepository {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final TypeReference<List<Thinking.Part>> PARTS = new TypeReference<>() {
    };

    @Inject
    EntityManager em;

    @Override
    @Transactional
    @SuppressWarnings("unchecked")
    public List<Conversation> list(UUID projectId) {
        List<Object[]> rows = em.createNativeQuery("""
                select id, project_id, name, created_at, updated_at from conversation
                where project_id = ?1 order by updated_at desc, created_at desc""")
                .setParameter(1, projectId.toString()).getResultList();
        return rows.stream().map(SqliteConversationRepository::conversation).toList();
    }

    @Override
    @Transactional
    @SuppressWarnings("unchecked")
    public Optional<Conversation> find(UUID id) {
        List<Object[]> rows = em.createNativeQuery(
                "select id, project_id, name, created_at, updated_at from conversation where id = ?1")
                .setParameter(1, id.toString()).getResultList();
        return rows.stream().findFirst().map(SqliteConversationRepository::conversation);
    }

    @Override
    @Transactional
    public void save(Conversation c) {
        em.createNativeQuery("""
                insert into conversation (id, project_id, name, created_at, updated_at) values (?1, ?2, ?3, ?4, ?5)
                on conflict (id) do update set name = excluded.name, updated_at = excluded.updated_at""")
                .setParameter(1, c.id().toString()).setParameter(2, c.projectId().toString())
                .setParameter(3, c.name()).setParameter(4, c.createdAt().toString())
                .setParameter(5, c.updatedAt().toString()).executeUpdate();
    }

    @Override
    @Transactional
    public void delete(UUID id) {
        em.createNativeQuery("delete from conversation where id = ?1").setParameter(1, id.toString()).executeUpdate();
    }

    @Override
    @Transactional
    @SuppressWarnings("unchecked")
    public List<ConversationMessage> messages(UUID conversationId) {
        List<Object[]> rows = em.createNativeQuery("""
                select id, ordinal, role, text, state, history_truncated, created_at, specification_version,
                    context_kind, context_ref, context_label, context_withdrawn
                from conversation_message
                where conversation_id = ?1 order by ordinal""")
                .setParameter(1, conversationId.toString()).getResultList();
        return rows.stream().map(r -> new ConversationMessage(UUID.fromString((String) r[0]), conversationId,
                ((Number) r[1]).intValue(), MessageRole.valueOf((String) r[2]), (String) r[3],
                MessageState.valueOf((String) r[4]), ((Number) r[5]).intValue() != 0, Instant.parse((String) r[6]),
                r[7] == null ? null : ((Number) r[7]).intValue(),
                trace(r)))
                .toList();
    }

    @Override
    @Transactional
    public void saveMessage(ConversationMessage m) {
        em.createNativeQuery("""
                insert into conversation_message (id, conversation_id, ordinal, role, text, state, history_truncated,
                    created_at, specification_version, context_kind, context_ref, context_label, context_withdrawn)
                    values (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12, ?13)
                on conflict (id) do update set text = excluded.text, state = excluded.state,
                    history_truncated = excluded.history_truncated,
                    specification_version = excluded.specification_version""")
                .setParameter(1, m.id().toString()).setParameter(2, m.conversationId().toString())
                .setParameter(3, m.ordinal()).setParameter(4, m.role().name()).setParameter(5, m.text())
                .setParameter(6, m.state().name()).setParameter(7, m.historyTruncated() ? 1 : 0)
                .setParameter(8, m.createdAt().toString()).setParameter(9, m.specificationVersion())
                .setParameter(10, m.context() == null || m.context().withdrawn() ? null : m.context().kind().name())
                .setParameter(11, m.context() == null ? null : m.context().ref())
                .setParameter(12, m.context() == null || m.context().withdrawn() ? null : m.context().label())
                .setParameter(13, m.context() != null && m.context().withdrawn() ? 1 : 0).executeUpdate();
    }

    /** Contexte relu (028) ; une question partie sans contexte n'a que la marque (029, R9). */
    private static ContextTrace trace(Object[] r) {
        if (r[11] != null && ((Number) r[11]).intValue() == 1) {
            return ContextTrace.withdrawnTrace();
        }
        return r[8] == null ? null : new ContextTrace(ScreenKind.valueOf((String) r[8]), (String) r[9], (String) r[10]);
    }

    @Override
    @Transactional
    public void saveStep(UUID messageId, SearchStep s) {
        em.createNativeQuery("""
                insert into conversation_step (message_id, ordinal, query, kinds, hits) values (?1, ?2, ?3, ?4, ?5)
                on conflict (message_id, ordinal) do update set query = excluded.query, kinds = excluded.kinds,
                    hits = excluded.hits""")
                .setParameter(1, messageId.toString()).setParameter(2, s.ordinal()).setParameter(3, s.query())
                .setParameter(4, s.kinds().stream().map(Enum::name).sorted().collect(Collectors.joining(",")))
                .setParameter(5, s.hits()).executeUpdate();
    }

    @Override
    @Transactional
    @SuppressWarnings("unchecked")
    public List<SearchStep> steps(UUID messageId) {
        List<Object[]> rows = em.createNativeQuery(
                "select ordinal, query, kinds, hits from conversation_step where message_id = ?1 order by ordinal")
                .setParameter(1, messageId.toString()).getResultList();
        return rows.stream().map(r -> new SearchStep(((Number) r[0]).intValue(), (String) r[1], kinds((String) r[2]),
                ((Number) r[3]).intValue())).toList();
    }

    @Override
    @Transactional
    public void saveSources(UUID messageId, List<CitedSource> sources) {
        em.createNativeQuery("delete from conversation_source where message_id = ?1")
                .setParameter(1, messageId.toString()).executeUpdate();
        for (CitedSource s : sources) {
            Provenance p = s.provenance();
            em.createNativeQuery(
                    "insert into conversation_source (message_id, n, kind, ref, title, origin, updated_at, level)"
                            + " values (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8)")
                    .setParameter(1, messageId.toString()).setParameter(2, s.n()).setParameter(3, s.kind().name())
                    .setParameter(4, s.ref()).setParameter(5, s.title())
                    .setParameter(6, p == null ? null : p.origin().name())
                    .setParameter(7, p == null || p.updatedAt() == null ? null : p.updatedAt().toString())
                    .setParameter(8, p == null || p.level() == null ? null : p.level().name()).executeUpdate();
        }
    }

    @Override
    @Transactional
    public void clearTurn(UUID messageId) {
        em.createNativeQuery("delete from conversation_step where message_id = ?1")
                .setParameter(1, messageId.toString()).executeUpdate();
        em.createNativeQuery("delete from conversation_source where message_id = ?1")
                .setParameter(1, messageId.toString()).executeUpdate();
        em.createNativeQuery("delete from conversation_thinking where message_id = ?1")
                .setParameter(1, messageId.toString()).executeUpdate();
    }

    @Override
    @Transactional
    public void saveThinking(UUID messageId, Thinking thinking) {
        em.createNativeQuery("""
                insert into conversation_thinking (message_id, parts, duration_ms) values (?1, ?2, ?3)
                on conflict (message_id) do update set parts = excluded.parts, duration_ms = excluded.duration_ms""")
                .setParameter(1, messageId.toString()).setParameter(2, JSON.writeValueAsString(thinking.parts()))
                .setParameter(3, thinking.durationMs()).executeUpdate();
    }

    @Override
    @Transactional
    @SuppressWarnings("unchecked")
    public Optional<Thinking> thinking(UUID messageId) {
        List<Object[]> rows = em.createNativeQuery(
                "select parts, duration_ms from conversation_thinking where message_id = ?1")
                .setParameter(1, messageId.toString()).getResultList();
        return rows.stream().findFirst()
                .map(r -> new Thinking(JSON.readValue((String) r[0], PARTS), ((Number) r[1]).longValue()));
    }

    @Override
    @Transactional
    @SuppressWarnings("unchecked")
    public List<CitedSource> sources(UUID messageId) {
        List<Object[]> rows = em.createNativeQuery(
                "select n, kind, ref, title, origin, updated_at, level from conversation_source where message_id = ?1"
                        + " order by rowid")
                .setParameter(1, messageId.toString()).getResultList();
        return rows.stream().map(r -> new CitedSource(((Number) r[0]).intValue(), SourceKind.valueOf((String) r[1]),
                (String) r[2], (String) r[3], provenance(r))).toList();
    }

    /** Provenance enregistrée (016) ; {@code null} pour un message antérieur. */
    private static Provenance provenance(Object[] r) {
        if (r[4] == null) {
            return null;
        }
        SourceOrigin origin = SourceOrigin.valueOf((String) r[4]);
        return new Provenance(origin, r[5] == null ? null : Instant.parse((String) r[5]),
                r[6] == null || !origin.adjustable() ? null : Reliability.valueOf((String) r[6]));
    }

    @Override
    @Transactional
    public void link(UUID conversationId, UUID sessionId) {
        em.createNativeQuery("insert or ignore into conversation_session (conversation_id, session_id) values (?1, ?2)")
                .setParameter(1, conversationId.toString()).setParameter(2, sessionId.toString()).executeUpdate();
    }

    @Override
    @Transactional
    @SuppressWarnings("unchecked")
    public List<UUID> sessions(UUID conversationId) {
        List<String> rows = em.createNativeQuery(
                "select session_id from conversation_session where conversation_id = ?1 order by rowid")
                .setParameter(1, conversationId.toString()).getResultList();
        return rows.stream().map(UUID::fromString).toList();
    }

    @Override
    @Transactional
    @SuppressWarnings("unchecked")
    public Optional<UUID> conversationOf(UUID sessionId) {
        List<String> rows = em.createNativeQuery(
                "select conversation_id from conversation_session where session_id = ?1")
                .setParameter(1, sessionId.toString()).getResultList();
        return rows.stream().findFirst().map(UUID::fromString);
    }

    @Override
    @Transactional
    public int interruptRunning() {
        return em.createNativeQuery("update conversation_message set state = 'INCOMPLETE' where state = 'RUNNING'")
                .executeUpdate();
    }

    @Override
    @Transactional
    @SuppressWarnings("unchecked")
    public Optional<ConversationMemory> memory(UUID conversationId) {
        List<Object[]> rows = em.createNativeQuery(
                "select summary, covered_until, updated_at from conversation_memory where conversation_id = ?1")
                .setParameter(1, conversationId.toString()).getResultList();
        return rows.stream().findFirst().map(r -> new ConversationMemory((String) r[0], ((Number) r[1]).intValue(),
                Instant.parse((String) r[2])));
    }

    @Override
    @Transactional
    public void saveMemory(UUID conversationId, ConversationMemory memory) {
        em.createNativeQuery("""
                insert into conversation_memory (conversation_id, summary, covered_until, updated_at)
                values (?1, ?2, ?3, ?4)
                on conflict (conversation_id) do update set summary = excluded.summary,
                    covered_until = excluded.covered_until, updated_at = excluded.updated_at""")
                .setParameter(1, conversationId.toString()).setParameter(2, memory.summary())
                .setParameter(3, memory.coveredUntil()).setParameter(4, memory.updatedAt().toString()).executeUpdate();
    }

    private static Conversation conversation(Object[] r) {
        return new Conversation(UUID.fromString((String) r[0]), UUID.fromString((String) r[1]), (String) r[2],
                Instant.parse((String) r[3]), Instant.parse((String) r[4]));
    }

    private static java.util.Set<SourceKind> kinds(String raw) {
        return raw == null || raw.isBlank() ? java.util.Set.of()
                : Arrays.stream(raw.split(",")).map(SourceKind::valueOf).collect(Collectors.toSet());
    }
}
