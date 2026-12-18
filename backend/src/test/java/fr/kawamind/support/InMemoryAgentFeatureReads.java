package fr.kawamind.support;

import fr.kawamind.domain.agent.AgentFeatureRead;
import fr.kawamind.domain.port.AgentFeatureReads;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/** Lectures des features par connexion d'agent, en mémoire (035). */
public class InMemoryAgentFeatureReads implements AgentFeatureReads {

    public final Map<String, AgentFeatureRead> rows = new ConcurrentHashMap<>();

    private static String id(String connection, String key) {
        return connection + "|" + key;
    }

    @Override
    public Optional<AgentFeatureRead> find(String connection, String issueKey) {
        return Optional.ofNullable(rows.get(id(connection, issueKey)));
    }

    @Override
    public void save(AgentFeatureRead read) {
        rows.put(id(read.connection(), read.issueKey()), read);
    }

    @Override
    public Set<String> readSince(Instant since) {
        return rows.values().stream().filter(r -> !r.readAt().isBefore(since)).map(AgentFeatureRead::issueKey)
                .collect(Collectors.toSet());
    }

    @Override
    public void purgeBefore(Instant before) {
        rows.values().removeIf(r -> r.readAt().isBefore(before));
    }
}
