package fr.kawamind.domain.port;

import fr.kawamind.domain.agent.AgentFeatureRead;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;

/** Lectures des features par connexion d'agent (035, {@code agent_feature_read}). */
public interface AgentFeatureReads {

    Optional<AgentFeatureRead> find(String connection, String issueKey);

    void save(AgentFeatureRead read);

    /** Clés lues par un agent depuis {@code since}. */
    Set<String> readSince(Instant since);

    void purgeBefore(Instant before);
}
