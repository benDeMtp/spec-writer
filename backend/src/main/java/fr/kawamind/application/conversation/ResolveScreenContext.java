package fr.kawamind.application.conversation;

import fr.kawamind.application.conversation.ConversationSearch.Found;
import fr.kawamind.application.jira.JiraScope;
import fr.kawamind.domain.conversation.ContextTrace;
import fr.kawamind.domain.conversation.ScreenRef;
import fr.kawamind.domain.conversation.SourceKind;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.jira.LinkedJiraTicket;
import fr.kawamind.domain.knowledge.KnowledgeItem;
import fr.kawamind.domain.knowledge.KnowledgeKind;
import fr.kawamind.domain.feature.StoryFeature;
import fr.kawamind.domain.port.StoryFeatureRepository;
import fr.kawamind.domain.port.KnowledgeIndex;
import fr.kawamind.domain.port.LinkedTicketRepository;
import fr.kawamind.domain.port.SessionRepository;
import fr.kawamind.domain.port.SpecificationRepository;
import fr.kawamind.domain.session.Session;
import fr.kawamind.domain.session.StoryNature;
import fr.kawamind.domain.specification.SpecificationVersion;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import fr.kawamind.domain.port.ProjectSprints;
import java.util.UUID;

/**
 * Contexte de l'écran d'où part une question (028, research.md R5) : l'objet affiché est relu ici,
 * jamais pris du navigateur. Une version donne ses sections, une story sa dernière version ou, pas
 * encore rédigée, le texte du ticket importé ou le besoin saisi ; un ticket Jira son texte indexé,
 * sauf hors du périmètre du projet (024). Un objet absent ou d'un autre projet est introuvable.
 */
public class ResolveScreenContext {

    static final String OUT_OF_SCOPE = " (hors périmètre)";

    /** Contexte résolu : libellé affiché, phrase donnée à l'agent, sources en tête du tour. */
    public record ScreenContext(ScreenRef ref, String label, String about, List<Found> sources,
            List<String> notCompared, boolean outOfScope) {

        public ScreenContext {
            sources = List.copyOf(sources);
            notCompared = List.copyOf(notCompared);
        }

        public ContextTrace trace() {
            return ContextTrace.of(ref, label);
        }
    }

    /** Ce que l'écran affiche avant l'envoi (FR-007). */
    public record Label(ScreenRef ref, String label, boolean outOfScope) {
    }

    private final SessionRepository sessions;
    private final SpecificationRepository versions;
    private final LinkedTicketRepository linked;
    private final KnowledgeIndex index;
    private final JiraScope scope;

    /** Suffixe du libellé d'une story qui a une feature (029). */
    public static final String FEATURE_SUFFIX = " · feature : ";
    private StoryFeatureRepository features;
    /** Sprints du projet (031, FR-008) ; sans eux (null), le libellé ne dit pas le sprint. */
    private ProjectSprints sprints;

    public ResolveScreenContext(SessionRepository sessions, SpecificationRepository versions,
            LinkedTicketRepository linked, KnowledgeIndex index, JiraScope scope) {
        this.sessions = sessions;
        this.versions = versions;
        this.linked = linked;
        this.index = index;
        this.scope = scope == null ? JiraScope.OPEN : scope;
    }

    /** Libellé seul, sans lire de contenu au-delà de l'objet. */
    public Label label(UUID projectId, ScreenRef ref) {
        return switch (ref.kind()) {
            case STORY -> {
                Session s = session(projectId, ref.sessionId());
                yield new Label(ref, storyLabel(s) + featureSuffix(s.id()), false);
            }
            case VERSION -> {
                Session s = session(projectId, ref.sessionId());
                version(s, ref.version());
                yield new Label(ref, versionLabel(s, ref.version()) + featureSuffix(s.id()), false);
            }
            case JIRA_ISSUE -> {
                KnowledgeItem item = ticket(projectId, ref.key());
                boolean in = scope.issue(projectId, ref.key());
                yield new Label(ref, issueLabel(item) + (in ? "" : OUT_OF_SCOPE), !in);
            }
        };
    }

    /** Sprint en cours des stories, dit dans leur libellé (031, FR-008). */
    public ResolveScreenContext withSprints(ProjectSprints projectSprints) {
        this.sprints = projectSprints;
        return this;
    }

    /** Feature des stories, pour le libellé de la ligne « L'agent voit » (029, FR-011). */
    public ResolveScreenContext withFeatures(StoryFeatureRepository storyFeatures) {
        this.features = storyFeatures;
        return this;
    }

    /** « · feature : <titre> » quand la story a une feature transmise. */
    private String featureSuffix(UUID sessionId) {
        if (features == null) {
            return "";
        }
        return features.find(sessionId).filter(StoryFeature::transmissible)
                .map(f -> FEATURE_SUFFIX + f.page().title()).orElse("");
    }

    /** Contexte complet : {@code room} caractères pour son contenu. */
    public ScreenContext resolve(UUID projectId, ScreenRef ref, int room) {
        return switch (ref.kind()) {
            case VERSION -> {
                Session s = session(projectId, ref.sessionId());
                SpecificationVersion v = version(s, ref.version());
                yield ofVersion(ref, versionLabel(s, v.number()), s, v, room);
            }
            case STORY -> {
                Session s = session(projectId, ref.sessionId());
                Optional<SpecificationVersion> latest = versions.list(s.id()).stream()
                        .max(Comparator.comparingInt(SpecificationVersion::number));
                yield latest.map(v -> ofVersion(ref, storyLabel(s), s, v, room))
                        .orElseGet(() -> unwritten(ref, s, room));
            }
            case JIRA_ISSUE -> {
                KnowledgeItem item = ticket(projectId, ref.key());
                String label = issueLabel(item);
                if (!scope.issue(projectId, ref.key())) {
                    yield new ScreenContext(ref, label + OUT_OF_SCOPE, about(label + OUT_OF_SCOPE), List.of(), List.of(),
                            true);
                }
                String body = item.status() == null ? item.body() : "[" + item.status() + "] " + item.body();
                yield new ScreenContext(ref, label, about(label),
                        List.of(new Found(SourceKind.TICKET, item.ref(), item.title(), cut(body, room))), List.of(), false);
            }
        };
    }

    private ScreenContext ofVersion(ScreenRef ref, String label, Session s, SpecificationVersion v, int room) {
        DiscussionSources.Fitted fitted = DiscussionSources.of(s.id(), s.name(), v.number(), v.markdown(), room);
        return new ScreenContext(ref, label, about(label + " (version " + v.number() + ")"), fitted.found(),
                fitted.notCompared(), false);
    }

    /** Story pas encore rédigée : le texte du ticket importé (026), sinon le besoin saisi. */
    private ScreenContext unwritten(ScreenRef ref, Session s, int room) {
        String label = storyLabel(s);
        String text = linked.findBySession(s.id()).map(LinkedJiraTicket::importedText).filter(t -> !t.isBlank())
                .orElse(s.need().text());
        Found found = new Found(SourceKind.SPECIFICATION, ConversationSearch.SPEC_PREFIX + s.id(),
                s.name() + " (pas encore rédigée)", cut(text, room));
        return new ScreenContext(ref, label, about(label + ", pas encore rédigée"), List.of(found), List.of(), false);
    }

    private Session session(UUID projectId, UUID sessionId) {
        return sessions.find(sessionId).filter(s -> s.projectId().equals(projectId))
                .orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND));
    }

    private SpecificationVersion version(Session s, int number) {
        return versions.find(s.id(), number).orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND));
    }

    private KnowledgeItem ticket(UUID projectId, String key) {
        return index.find(projectId, new KnowledgeIndex.Key(KnowledgeKind.TICKET, key, 0))
                .orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND));
    }

    private String storyLabel(Session s) {
        String key = linked.findBySession(s.id()).map(LinkedJiraTicket::issueKey).orElse(null);
        // 030 (R12) : l'agent sait qu'une story technique peut n'avoir ni use case ni scénario
        String story = s.nature() == StoryNature.TECHNICAL ? "Story technique" : "Story";
        String label = key == null ? story + " · " + s.name() : story + " " + key + " · " + s.name();
        return label + sprintSuffix(s.projectId(), key);
    }

    /** « (sprint en cours : nom) » quand le ticket lié est dans un sprint en cours (031). */
    private String sprintSuffix(UUID projectId, String key) {
        if (sprints == null || key == null) {
            return "";
        }
        return sprints.current(projectId).flatMap(snapshot -> snapshot.sprintOf(key))
                .map(sprint -> " (sprint en cours : " + sprint.name() + ")").orElse("");
    }

    private static String versionLabel(Session s, int number) {
        return s.name() + ", v" + number;
    }

    private static String issueLabel(KnowledgeItem item) {
        return "Ticket " + item.ref() + " · " + item.title();
    }

    private static String about(String label) {
        return "L'utilisateur regarde : " + label;
    }

    private static String cut(String text, int room) {
        String t = text == null ? "" : text.strip();
        return t.length() <= room ? t : t.substring(0, Math.max(0, room - 1)) + "…";
    }
}
