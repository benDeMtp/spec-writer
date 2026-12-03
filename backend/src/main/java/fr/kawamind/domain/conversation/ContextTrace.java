package fr.kawamind.domain.conversation;

import java.util.Objects;

/**
 * Contexte d'écran avec lequel un message de l'utilisateur est parti (028, FR-010) : type,
 * référence ({@link ScreenRef#ref()}) et libellé lisible, 200 caractères au plus. Une question partie
 * « sans contexte » (contexte retiré dans le panneau, 029 R9) n'a ni type ni référence.
 */
public record ContextTrace(ScreenKind kind, String ref, String label, boolean withdrawn) {

    public static final int MAX_LABEL = 200;
    public static final String WITHDRAWN_LABEL = "Sans contexte";

    public ContextTrace {
        if (withdrawn) {
            kind = null;
            ref = null;
            label = WITHDRAWN_LABEL;
        } else {
            Objects.requireNonNull(kind);
            Objects.requireNonNull(ref);
            label = label == null || label.isBlank() ? ref : label.strip();
            if (label.length() > MAX_LABEL) {
                label = label.substring(0, MAX_LABEL - 1).stripTrailing() + "…";
            }
        }
    }

    public ContextTrace(ScreenKind kind, String ref, String label) {
        this(kind, ref, label, false);
    }

    public static ContextTrace of(ScreenRef ref, String label) {
        return new ContextTrace(ref.kind(), ref.ref(), label);
    }

    /** Question partie sans contexte : ni l'écran ni la feature ne sont transmis (029, FR-017). */
    public static ContextTrace withdrawnTrace() {
        return new ContextTrace(null, null, null, true);
    }

    /** L'écran désigné, ou {@code null} pour une question partie sans contexte. */
    public ScreenRef screen() {
        return withdrawn ? null : ScreenRef.parse(kind, ref);
    }
}
