package fr.kawamind.domain.port;

import fr.kawamind.domain.session.ImplementationStatus;
import fr.kawamind.domain.session.StatusMapping;
import fr.kawamind.domain.session.TrackerStatus;
import java.util.UUID;

/**
 * Gestionnaire de tickets vu par les statuts d'une story (033, FR-016, research R3) : lire le statut du
 * ticket, le faire passer au statut qui correspond à un statut d'implémentation. Jira aujourd'hui ;
 * un autre gestionnaire fournit le même service sans changer les règles des statuts.
 *
 * <p>Erreurs (DomainException) : ticket injoignable ({@code JIRA_UNREACHABLE}), transition refusée
 * ({@code JIRA_REFUSED}) ou absente ({@code NO_TRANSITION}).
 */
public interface StoryTracker {

    /** Statut actuel du ticket. */
    TrackerStatus read(UUID projectId, String issueKey);

    /** Fait passer le ticket au statut visé, sauf s'il y est déjà ; rend le statut relu ensuite. */
    TrackerStatus move(UUID projectId, String issueKey, ImplementationStatus target, StatusMapping mapping);
}
