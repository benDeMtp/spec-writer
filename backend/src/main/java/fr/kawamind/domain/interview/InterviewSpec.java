package fr.kawamind.domain.interview;

import java.util.Set;
import java.util.UUID;

/**
 * Une spécification d'une séance (021, data-model.md) : son rang, la version relue (fixée au
 * démarrage), les points écartés à la préparation, et la version créée par sa révision. Version 0
 * (037, R6) : le texte du ticket d'une story pas encore rédigée, relu sur l'instantané
 * {@code ticketText} pris au démarrage ; {@code appliedVersion} 0 quand sa révision est appliquée.
 */
public record InterviewSpec(UUID interviewId, UUID sessionId, int rank, Integer version, Set<String> excluded,
        Integer appliedVersion, String ticketText) {

    public InterviewSpec {
        excluded = excluded == null ? Set.of() : Set.copyOf(excluded);
    }

    public InterviewSpec(UUID interviewId, UUID sessionId, int rank, Integer version, Set<String> excluded,
            Integer appliedVersion) {
        this(interviewId, sessionId, rank, version, excluded, appliedVersion, null);
    }

    /** Relit le texte du ticket (037). */
    public boolean onTicketText() {
        return version != null && version == 0;
    }

    public InterviewSpec withVersion(Integer relu) {
        return new InterviewSpec(interviewId, sessionId, rank, relu, excluded, appliedVersion, ticketText);
    }

    /** Démarrage sur le texte du ticket : version 0 et instantané du texte. */
    public InterviewSpec withTicketText(String text) {
        return new InterviewSpec(interviewId, sessionId, rank, 0, excluded, appliedVersion, text);
    }

    public InterviewSpec withApplied(int number) {
        return new InterviewSpec(interviewId, sessionId, rank, version, excluded, number, ticketText);
    }
}
