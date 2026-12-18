package fr.kawamind.domain.port;

import fr.kawamind.domain.jira.TicketWatch;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Surveillance des tickets liés (035, {@code ticket_watch}). */
public interface TicketWatchRepository {

    Optional<TicketWatch> find(UUID sessionId);

    void save(TicketWatch watch);

    List<TicketWatch> all();
}
