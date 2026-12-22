package fr.kawamind.domain.port;

import fr.kawamind.domain.jira.TicketTextEdit;
import java.util.List;
import java.util.UUID;

/** Historique des retouches du texte d'un ticket (037, {@code ticket_text_edit}). */
public interface TicketTextEdits {

    void save(TicketTextEdit edit);

    /** Les {@code limit} dernières retouches de la story, la plus récente d'abord. */
    List<TicketTextEdit> latest(UUID sessionId, int limit);
}
