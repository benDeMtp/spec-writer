package fr.kawamind.support;

import fr.kawamind.domain.jira.TicketTextEdit;
import fr.kawamind.domain.port.TicketTextEdits;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/** Historique des retouches du texte d'un ticket, en mémoire (037). */
public class InMemoryTicketTextEdits implements TicketTextEdits {

    public final List<TicketTextEdit> rows = Collections.synchronizedList(new ArrayList<>());

    @Override
    public void save(TicketTextEdit edit) {
        rows.add(edit);
    }

    @Override
    public List<TicketTextEdit> latest(UUID sessionId, int limit) {
        List<TicketTextEdit> mine = new ArrayList<>(rows.stream().filter(e -> e.sessionId().equals(sessionId)).toList());
        Collections.reverse(mine);
        return mine.stream().limit(limit).toList();
    }
}
