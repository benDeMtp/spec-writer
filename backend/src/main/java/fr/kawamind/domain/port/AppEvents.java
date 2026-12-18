package fr.kawamind.domain.port;

import fr.kawamind.domain.sync.SourceUpdated;
import fr.kawamind.domain.sync.TicketChanged;

/** Événements de l'application vers les onglets ouverts (017, US3, research.md R5). */
@FunctionalInterface
public interface AppEvents {

    void publish(SourceUpdated event);

    /** 035 (R5) : le ticket d'une story liée a changé dans Jira ; ignoré par défaut. */
    default void publish(TicketChanged event) {
    }
}
