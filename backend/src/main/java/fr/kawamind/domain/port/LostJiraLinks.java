package fr.kawamind.domain.port;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Ticket lié à une spécification puis supprimé dans Jira (024, research R8). */
public interface LostJiraLinks {

    void record(UUID sessionId, String issueKey, Instant at);

    Optional<String> find(UUID sessionId);

    /** Sessions dont le ticket lié a été supprimé, lues en une fois pour la liste des stories (027). */
    Set<UUID> sessions();

    void clear(UUID sessionId);
}
