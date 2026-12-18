package fr.kawamind.support;

import fr.kawamind.domain.jira.TicketWatch;
import fr.kawamind.domain.port.TicketWatchRepository;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Surveillance des tickets liés, en mémoire (035). */
public class InMemoryTicketWatches implements TicketWatchRepository {

    public final Map<UUID, TicketWatch> rows = new ConcurrentHashMap<>();

    @Override
    public Optional<TicketWatch> find(UUID sessionId) {
        return Optional.ofNullable(rows.get(sessionId));
    }

    @Override
    public void save(TicketWatch watch) {
        rows.put(watch.sessionId(), watch);
    }

    @Override
    public List<TicketWatch> all() {
        return List.copyOf(rows.values());
    }
}
