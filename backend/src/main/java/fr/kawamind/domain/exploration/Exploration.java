package fr.kawamind.domain.exploration;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Lecture d'un document pour une demande (025, data-model) : passages retenus, écartés, ancres
 * corrigées, surplus au-delà de la part, modèle utilisé et repli, réutilisation du cache, échec.
 */
public record Exploration(String ref, String title, String model, String fallback, Outcome outcome,
        List<Passage> passages, int discarded, int corrected, int overflow, boolean reused, Instant reusedAt,
        String failure) {

    /** Au moins un passage retenu ; rien de pertinent ; échec, le document est coupé comme avant. */
    public enum Outcome {
        EXPLORED, NOTHING, FAILED
    }

    public Exploration {
        passages = passages == null ? List.of() : List.copyOf(passages);
    }

    public static Exploration of(String ref, String title, String model, List<Passage> passages, int discarded,
            int corrected) {
        return new Exploration(ref, title, model, null, passages.isEmpty() ? Outcome.NOTHING : Outcome.EXPLORED,
                passages, discarded, corrected, 0, false, null, null);
    }

    public static Exploration failed(String ref, String title, String model, String failure) {
        return new Exploration(ref, title, model, null, Outcome.FAILED, List.of(), 0, 0, 0, false, null, failure);
    }

    /** Une exploration en échec n'est pas gardée (FR-011a). */
    public boolean cacheable() {
        return outcome != Outcome.FAILED;
    }

    public boolean explored() {
        return outcome == Outcome.EXPLORED;
    }

    /** Taille transmise : la somme des passages. */
    public int chars() {
        return passages.stream().mapToInt(p -> p.text().length()).sum();
    }

    /** Passages gardés dans l'ordre du document jusqu'à {@code part} caractères ; le surplus est compté. */
    public Exploration capToPart(int part) {
        List<Passage> kept = new ArrayList<>();
        int used = 0;
        int over = 0;
        for (Passage p : passages) {
            if (used + p.text().length() <= part) {
                kept.add(p);
                used += p.text().length();
            } else {
                over++;
            }
        }
        Outcome o = outcome == Outcome.FAILED ? outcome : kept.isEmpty() ? Outcome.NOTHING : Outcome.EXPLORED;
        return new Exploration(ref, title, model, fallback, o, kept, discarded, corrected, overflow + over, reused,
                reusedAt, failure);
    }

    public Exploration reusedFrom(Instant at) {
        return new Exploration(ref, title, model, fallback, outcome, passages, discarded, corrected, overflow, true,
                at, failure);
    }

    public Exploration withFallback(String reason) {
        return new Exploration(ref, title, model, reason, outcome, passages, discarded, corrected, overflow, reused,
                reusedAt, failure);
    }

    public Exploration withRef(String newRef, String newTitle) {
        return new Exploration(newRef, newTitle, model, fallback, outcome, passages, discarded, corrected, overflow,
                reused, reusedAt, failure);
    }
}
