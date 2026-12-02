package fr.kawamind.application.conversation;

import fr.kawamind.application.conversation.ConversationSearch.Found;
import fr.kawamind.domain.conversation.SourceKind;
import fr.kawamind.domain.specification.SpecificationSections;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Spécification discutée comme sources de l'agent (011, research.md R2) : une source par section,
 * {@code spec:<session>@v<n>#<ancre>}, en tête des sources. Les sections qui ne tiennent pas dans
 * leur part sont réduites à leur titre et nommées parmi les sources non comparées.
 */
final class DiscussionSources {

    private DiscussionSources() {
    }

    /** Sections d'une version donnée : celles qui tiennent, puis les titres des autres. */
    record Fitted(List<Found> found, List<String> notCompared) {
    }

    static void add(Converse.Sources sources, DiscussSpecification.Context context, int room) {
        Fitted fitted = of(context.sessionId(), context.specificationName(), context.version(), context.markdown(), room);
        fitted.notCompared().forEach(sources::notCompared);
        sources.add(fitted.found());
    }

    /** Sections de la version {@code version} de la spécification de la story {@code sessionId} (028, R5). */
    static Fitted of(UUID sessionId, String name, int version, String markdown, int room) {
        List<Found> found = new ArrayList<>();
        List<String> notCompared = new ArrayList<>();
        for (SpecificationSections.Section s : SpecificationSections.fit(SpecificationSections.of(markdown), room)) {
            String title = name + ", " + s.title();
            if (s.partial()) {
                notCompared.add(title);
            } else {
                found.add(new Found(SourceKind.SPECIFICATION, ref(sessionId, version, s.anchor()), title, s.text()));
            }
        }
        return new Fitted(List.copyOf(found), List.copyOf(notCompared));
    }

    static String ref(DiscussSpecification.Context context, String anchor) {
        return ref(context.sessionId(), context.version(), anchor);
    }

    static String ref(UUID sessionId, int version, String anchor) {
        return ConversationSearch.SPEC_PREFIX + sessionId + "@v" + version + "#" + anchor;
    }

    /** Résultat de recherche qui vient de la spécification discutée. */
    static boolean isDiscussed(String ref, DiscussSpecification.Context context) {
        return ref.startsWith(ConversationSearch.SPEC_PREFIX + context.sessionId() + "@");
    }
}
