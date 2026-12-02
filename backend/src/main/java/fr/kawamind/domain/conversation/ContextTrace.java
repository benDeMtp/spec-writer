package fr.kawamind.domain.conversation;

import java.util.Objects;

/**
 * Contexte d'écran avec lequel un message de l'utilisateur est parti (028, FR-010) : type,
 * référence ({@link ScreenRef#ref()}) et libellé lisible, 200 caractères au plus.
 */
public record ContextTrace(ScreenKind kind, String ref, String label) {

    public static final int MAX_LABEL = 200;

    public ContextTrace {
        Objects.requireNonNull(kind);
        Objects.requireNonNull(ref);
        label = label == null || label.isBlank() ? ref : label.strip();
        if (label.length() > MAX_LABEL) {
            label = label.substring(0, MAX_LABEL - 1).stripTrailing() + "…";
        }
    }

    public static ContextTrace of(ScreenRef ref, String label) {
        return new ContextTrace(ref.kind(), ref.ref(), label);
    }

    public ScreenRef screen() {
        return ScreenRef.parse(kind, ref);
    }
}
