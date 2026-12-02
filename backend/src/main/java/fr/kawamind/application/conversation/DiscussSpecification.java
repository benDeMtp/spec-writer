package fr.kawamind.application.conversation;

import fr.kawamind.domain.attachment.Attachment;
import fr.kawamind.domain.conversation.Conversation;
import fr.kawamind.domain.conversation.SpecificationDiscussion;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.port.AttachmentRepository;
import fr.kawamind.domain.port.ClockPort;
import fr.kawamind.domain.port.ConversationRepository;
import fr.kawamind.domain.port.IdGenerator;
import fr.kawamind.domain.port.SessionRepository;
import fr.kawamind.domain.port.SpecificationDiscussionRepository;
import fr.kawamind.domain.port.SpecificationRepository;
import fr.kawamind.domain.session.Session;
import fr.kawamind.domain.specification.SpecificationVersion;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Conversation d'une story (011, puis 028 R6) : une conversation rattachée à la story, sur la
 * dernière version de sa spécification, ou sur le texte de la story tant qu'elle n'est pas rédigée.
 * Une seule conversation suivie par story ; « Nouvelle conversation de la story » en démarre une
 * autre, et l'ancienne reste dans la liste des conversations. Une story implémentée accepte encore
 * des questions : seule la proposition d'une nouvelle version y est refusée ({@link ProposeRevision}).
 */
public class DiscussSpecification {

    static final String PREFIX = "Story : ";

    /** Conversation suivie ; {@code version} nulle tant que la story n'est pas rédigée. */
    public record View(UUID conversationId, String specificationName, Integer version) {
    }

    /**
     * Ce que l'agent reçoit de la spécification discutée, à chaque tour ; {@code version} 0 et texte
     * vide pour une story pas encore rédigée (son texte passe par le contexte d'écran, 028).
     */
    public record Context(UUID conversationId, UUID sessionId, String specificationName, int version, String markdown,
            List<Attachment> attachments) {

        public Context {
            attachments = List.copyOf(attachments);
        }

        @Override
        public String toString() {
            return "Context[" + sessionId + ", v" + version + ", " + markdown.length() + " caractères]";
        }
    }

    private final SessionRepository sessions;
    private final SpecificationRepository versions;
    private final ConversationRepository conversations;
    private final SpecificationDiscussionRepository discussions;
    private final ClockPort clock;
    private final IdGenerator ids;
    private final AttachmentRepository attachments;

    public DiscussSpecification(SessionRepository sessions, SpecificationRepository versions,
            ConversationRepository conversations, SpecificationDiscussionRepository discussions, ClockPort clock,
            IdGenerator ids) {
        this(sessions, versions, conversations, discussions, clock, ids, null);
    }

    /** Avec les documents joints aux spécifications (009), transmis à l'agent comme documents désignés. */
    public DiscussSpecification(SessionRepository sessions, SpecificationRepository versions,
            ConversationRepository conversations, SpecificationDiscussionRepository discussions, ClockPort clock,
            IdGenerator ids, AttachmentRepository attachments) {
        this.attachments = attachments;
        this.sessions = sessions;
        this.versions = versions;
        this.conversations = conversations;
        this.discussions = discussions;
        this.clock = clock;
        this.ids = ids;
    }

    /** Discussion suivie, sans la créer. */
    public Optional<View> current(UUID sessionId) {
        return discussions.current(sessionId).map(d -> new View(d.conversationId(), d.specificationName(),
                latest(sessionId).map(SpecificationVersion::number).orElse(null)));
    }

    /** Conversation suivie, créée si la story n'en a pas encore. */
    public synchronized View open(UUID sessionId) {
        Session session = existing(sessionId);
        SpecificationDiscussion d = discussions.current(sessionId).orElseGet(() -> start(session));
        return new View(d.conversationId(), d.specificationName(), latestNumber(sessionId));
    }

    /** Nouvelle conversation suivie ; la précédente reste dans la liste des conversations. */
    public synchronized View fresh(UUID sessionId) {
        Session session = existing(sessionId);
        discussions.current(sessionId).ifPresent(d -> discussions.save(d.retired()));
        SpecificationDiscussion d = start(session);
        return new View(d.conversationId(), d.specificationName(), latestNumber(sessionId));
    }

    /**
     * Spécification discutée par la conversation, sur sa dernière version ; vide pour une
     * conversation ordinaire, ou dont la spécification a été supprimée.
     */
    public Optional<Context> of(UUID conversationId) {
        return discussions.ofConversation(conversationId).filter(SpecificationDiscussion::attached)
                .map(d -> latest(d.sessionId()).map(v -> new Context(conversationId, d.sessionId(),
                        d.specificationName(), v.number(), v.markdown(), attachmentsOf(d.sessionId())))
                        .orElseGet(() -> new Context(conversationId, d.sessionId(), d.specificationName(), 0, "",
                                attachmentsOf(d.sessionId()))));
    }

    private List<Attachment> attachmentsOf(UUID sessionId) {
        return attachments == null ? List.of() : attachments.list(sessionId);
    }

    private SpecificationDiscussion start(Session session) {
        String title = PREFIX + session.name();
        Conversation c = new Conversation(ids.next(), session.projectId(),
                title.length() > Conversation.MAX_NAME ? title.substring(0, Conversation.MAX_NAME) : title, clock.now(),
                clock.now());
        conversations.save(c);
        SpecificationDiscussion d = SpecificationDiscussion.start(c.id(), session.id(), session.name(), clock.now());
        discussions.save(d);
        return d;
    }

    private Session existing(UUID sessionId) {
        return sessions.find(sessionId).orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND));
    }

    private Integer latestNumber(UUID sessionId) {
        return latest(sessionId).map(SpecificationVersion::number).orElse(null);
    }

    private Optional<SpecificationVersion> latest(UUID sessionId) {
        return versions.list(sessionId).stream().max(Comparator.comparingInt(SpecificationVersion::number));
    }
}
