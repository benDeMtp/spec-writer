package fr.kawamind.domain.feature;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Feature d'une story (029, data-model.md) : la page Confluence qui décrit la feature métier dont
 * découle la story, retrouvée par l'Epic du ticket lié, choisie par l'utilisateur ou écartée.
 */
public record StoryFeature(UUID sessionId, FeatureMode mode, FeatureState state, FeatureReason reason, String epicKey,
        String epicSummary, FeaturePageRef page, List<FeaturePageRef> candidates, Instant checkedAt) {

    /** Candidates gardées au plus (data-model.md). */
    public static final int MAX_CANDIDATES = 20;

    public StoryFeature {
        Objects.requireNonNull(sessionId);
        Objects.requireNonNull(mode);
        Objects.requireNonNull(state);
        Objects.requireNonNull(checkedAt);
        epicSummary = epicSummary == null ? null : bounded(epicSummary.strip());
        candidates = candidates == null ? List.of()
                : List.copyOf(candidates.subList(0, Math.min(MAX_CANDIDATES, candidates.size())));
        if (state != FeatureState.NONE && state != FeatureState.UNREADABLE) {
            reason = null;
        }
    }

    public static StoryFeature found(UUID sessionId, Epic epic, FeaturePageRef page, Instant now) {
        return new StoryFeature(sessionId, FeatureMode.AUTO, FeatureState.FOUND, null, epic.key(), epic.summary(),
                Objects.requireNonNull(page), List.of(), now);
    }

    public static StoryFeature ambiguous(UUID sessionId, Epic epic, List<FeaturePageRef> candidates, Instant now) {
        return new StoryFeature(sessionId, FeatureMode.AUTO, FeatureState.AMBIGUOUS, null, epic.key(), epic.summary(),
                null, candidates, now);
    }

    public static StoryFeature none(UUID sessionId, FeatureReason reason, Epic epic, Instant now) {
        return new StoryFeature(sessionId, FeatureMode.AUTO, FeatureState.NONE, Objects.requireNonNull(reason),
                epic == null ? null : epic.key(), epic == null ? null : epic.summary(), null, List.of(), now);
    }

    public static StoryFeature chosen(UUID sessionId, FeaturePageRef page, Instant now) {
        return new StoryFeature(sessionId, FeatureMode.CHOSEN, FeatureState.CHOSEN, null, null, null,
                Objects.requireNonNull(page), List.of(), now);
    }

    public static StoryFeature excluded(UUID sessionId, Instant now) {
        return new StoryFeature(sessionId, FeatureMode.EXCLUDED, FeatureState.EXCLUDED, null, null, null, null,
                List.of(), now);
    }

    /** La page retenue ne se lit plus (supprimée, protégée) : rien n'est transmis (FR-021). */
    public StoryFeature unreadable(Instant now) {
        return new StoryFeature(sessionId, mode, FeatureState.UNREADABLE, FeatureReason.PAGE_UNREADABLE, epicKey,
                epicSummary, page, candidates, now);
    }

    /** La page retenue se lit de nouveau, ou sa vérification a réussi. */
    public StoryFeature readable(Instant now) {
        if (state != FeatureState.UNREADABLE || page == null || mode == FeatureMode.EXCLUDED) {
            return withCheckedAt(now);
        }
        FeatureState back = mode == FeatureMode.CHOSEN ? FeatureState.CHOSEN : FeatureState.FOUND;
        return new StoryFeature(sessionId, mode, back, null, epicKey, epicSummary, page, candidates, now);
    }

    /**
     * Applique une résolution automatique : en mode choisi ou écarté, le choix de l'utilisateur est
     * gardé et seule la date change (FR-010).
     */
    public StoryFeature resolvedAs(StoryFeature automatic) {
        if (mode == FeatureMode.AUTO) {
            return automatic;
        }
        return withCheckedAt(automatic.checkedAt());
    }

    public StoryFeature withCheckedAt(Instant now) {
        return new StoryFeature(sessionId, mode, state, reason, epicKey, epicSummary, page, candidates, now);
    }

    public boolean transmissible() {
        return state.transmissible() && page != null;
    }

    static String bounded(String text) {
        if (text == null) {
            return null;
        }
        return text.length() <= FeaturePageRef.MAX_TITLE ? text
                : text.substring(0, FeaturePageRef.MAX_TITLE - 1).stripTrailing() + "…";
    }

    /** Epic par lequel la feature a été cherchée (clé, titre). */
    public record Epic(String key, String summary) {
        public Epic {
            Objects.requireNonNull(key);
        }
    }
}
