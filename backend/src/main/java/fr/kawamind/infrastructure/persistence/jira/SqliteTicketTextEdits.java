package fr.kawamind.infrastructure.persistence.jira;

import fr.kawamind.domain.jira.TicketTextEdit;
import fr.kawamind.domain.port.TicketTextEdits;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** {@code ticket_text_edit} (migration V46, 037). */
@ApplicationScoped
public class SqliteTicketTextEdits implements TicketTextEdits {

    @Inject
    EntityManager em;

    @Override
    @Transactional
    public void save(TicketTextEdit edit) {
        em.createNativeQuery("""
                insert into ticket_text_edit (id, session_id, at, origin, before_text, after_text, conversation_id,
                interview_id) values (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8)""")
                .setParameter(1, edit.id().toString()).setParameter(2, edit.sessionId().toString())
                .setParameter(3, edit.at().toString()).setParameter(4, edit.origin().name())
                .setParameter(5, edit.before()).setParameter(6, edit.after())
                .setParameter(7, text(edit.conversationId())).setParameter(8, text(edit.interviewId()))
                .executeUpdate();
    }

    @Override
    @Transactional
    @SuppressWarnings("unchecked")
    public List<TicketTextEdit> latest(UUID sessionId, int limit) {
        List<Object[]> rows = em.createNativeQuery("""
                select id, session_id, at, origin, before_text, after_text, conversation_id, interview_id
                from ticket_text_edit where session_id = ?1 order by at desc, rowid desc limit ?2""")
                .setParameter(1, sessionId.toString()).setParameter(2, limit).getResultList();
        return rows.stream().map(r -> new TicketTextEdit(UUID.fromString((String) r[0]), UUID.fromString((String) r[1]),
                Instant.parse((String) r[2]), TicketTextEdit.Origin.valueOf((String) r[3]), (String) r[4],
                (String) r[5], uuid(r[6]), uuid(r[7]))).toList();
    }

    private static String text(UUID id) {
        return id == null ? null : id.toString();
    }

    private static UUID uuid(Object value) {
        return value == null ? null : UUID.fromString((String) value);
    }
}
