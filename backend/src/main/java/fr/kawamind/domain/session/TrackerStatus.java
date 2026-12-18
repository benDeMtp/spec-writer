package fr.kawamind.domain.session;

import java.time.Instant;
import java.util.Objects;

/**
 * Statut du ticket d'une story, tel que son gestionnaire de tickets l'affiche (033, research R1) : nom,
 * catégorie ({@code new}, {@code indeterminate}, {@code done}, ou nulle) et date de lecture.
 */
public record TrackerStatus(String issueKey, String name, String category, Instant readAt) {

    public TrackerStatus {
        Objects.requireNonNull(issueKey);
        Objects.requireNonNull(name);
        Objects.requireNonNull(readAt);
    }

    /** Statut de la story d'après ce statut de ticket. */
    public ImplementationStatus translated(StatusMapping mapping) {
        return mapping.statusOf(name, category);
    }
}
