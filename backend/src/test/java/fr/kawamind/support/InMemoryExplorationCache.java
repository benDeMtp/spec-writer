package fr.kawamind.support;

import fr.kawamind.domain.exploration.Exploration;
import fr.kawamind.domain.port.ExplorationCache;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** Explorations gardées en mémoire (025). */
public class InMemoryExplorationCache implements ExplorationCache {

    public final Map<Key, Kept> kept = new ConcurrentHashMap<>();

    @Override
    public Optional<Kept> find(Key key) {
        return Optional.ofNullable(kept.get(key));
    }

    @Override
    public void save(Key key, Exploration exploration, Instant at) {
        kept.put(key, new Kept(exploration, at));
    }
}
