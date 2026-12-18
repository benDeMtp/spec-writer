package fr.kawamind.domain.session;

import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.task.StatusCategory;
import fr.kawamind.domain.task.StatusName;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Correspondance des statuts d'une story avec ceux de son gestionnaire de tickets (033, research R2) :
 * pour chaque statut sauf le brouillon, une liste ordonnée de noms de statuts ; le premier est la
 * cible des transitions. Un statut absent des listes suit sa catégorie : à faire → prête, en cours →
 * en cours, terminé → implémentée. {@link #NONE} : pas de réglage, la catégorie décide toujours.
 */
public record StatusMapping(List<String> ready, List<String> inProgress, List<String> implemented) {

    public static final int MAX_NAME = 100;
    public static final int MAX_PER_STATUS = 50;
    public static final StatusMapping NONE = new StatusMapping(List.of(), List.of(), List.of());

    public StatusMapping {
        ready = ready == null ? List.of() : List.copyOf(ready);
        inProgress = inProgress == null ? List.of() : List.copyOf(inProgress);
        implemented = implemented == null ? List.of() : List.copyOf(implemented);
    }

    /** Réglage validé : noms de 1 à 100 caractères, 50 au plus par statut, aucun en double dans l'ensemble. */
    public static StatusMapping of(List<String> ready, List<String> inProgress, List<String> implemented) {
        Set<String> seen = new HashSet<>();
        return new StatusMapping(clean(ready, seen), clean(inProgress, seen), clean(implemented, seen));
    }

    private static List<String> clean(List<String> names, Set<String> seen) {
        List<String> out = new ArrayList<>();
        for (String raw : names == null ? List.<String>of() : names) {
            String name = raw == null ? "" : raw.strip();
            if (name.isEmpty() || name.length() > MAX_NAME) {
                throw invalid("Un statut Jira fait de 1 à " + MAX_NAME + " caractères.");
            }
            if (!seen.add(StatusName.normalize(name))) {
                throw invalid("Le statut Jira « " + name + " » est associé deux fois.");
            }
            out.add(name);
        }
        if (out.size() > MAX_PER_STATUS) {
            throw invalid("Associez " + MAX_PER_STATUS + " statuts Jira au plus à chaque statut.");
        }
        return out;
    }

    public boolean configured() {
        return !ready.isEmpty() || !inProgress.isEmpty() || !implemented.isEmpty();
    }

    /** Statut d'une story dont le ticket est dans ce statut ; jamais le brouillon. */
    public ImplementationStatus statusOf(String statusName, String category) {
        if (listed(implemented, statusName)) {
            return ImplementationStatus.IMPLEMENTED;
        }
        if (listed(inProgress, statusName)) {
            return ImplementationStatus.IN_PROGRESS;
        }
        if (listed(ready, statusName)) {
            return ImplementationStatus.READY;
        }
        return StatusCategory.fromKey(category).map(c -> switch (c) {
            case NEW -> ImplementationStatus.READY;
            case IN_PROGRESS -> ImplementationStatus.IN_PROGRESS;
            case DONE -> ImplementationStatus.IMPLEMENTED;
        }).orElse(ImplementationStatus.READY);
    }

    /**
     * Correspondance effective quand le projet règle le statut d'arrivée des tâches (023) : sans liste
     * « implémentée », ce statut vaut implémentée, sauf s'il est déjà associé à un autre statut.
     */
    public StatusMapping withArrival(String arrivalStatus) {
        if (arrivalStatus == null || arrivalStatus.isBlank() || !implemented.isEmpty()
                || listed(ready, arrivalStatus) || listed(inProgress, arrivalStatus)) {
            return this;
        }
        return new StatusMapping(ready, inProgress, List.of(arrivalStatus));
    }

    /** Statut Jira visé pour ce statut : le premier de sa liste, vide sans réglage. */
    public Optional<String> target(ImplementationStatus status) {
        List<String> names = switch (status) {
            case READY -> ready;
            case IN_PROGRESS -> inProgress;
            case IMPLEMENTED -> implemented;
            case DRAFT -> List.of();
        };
        return names.stream().findFirst();
    }

    private static boolean listed(List<String> names, String statusName) {
        return names.stream().anyMatch(n -> StatusName.same(n, statusName));
    }

    private static DomainException invalid(String message) {
        return new DomainException(ErrorCode.VALIDATION_FAILED, message);
    }
}
