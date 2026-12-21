package fr.kawamind.application.specification;

import fr.kawamind.domain.jira.TicketTextEdit;
import fr.kawamind.domain.port.ClockPort;
import fr.kawamind.domain.port.IdGenerator;
import fr.kawamind.domain.port.TextDiff;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Propositions de l'IA sur le texte d'un ticket repris tel quel (037, R3), en attente de relecture
 * par diff. Gardées en mémoire comme celles de {@link ProposalStore}, 30 minutes au plus ; jamais
 * enregistrées.
 */
public class TicketTextProposals {

    public static final Duration TTL = ProposalStore.TTL;

    /** D'où vient la proposition : discussion (011) ou révision de séance (021). */
    public enum Origin {
        DISCUSSION, INTERVIEW;

        public TicketTextEdit.Origin edit() {
            return this == INTERVIEW ? TicketTextEdit.Origin.INTERVIEW : TicketTextEdit.Origin.AI;
        }
    }

    /**
     * {@code baseHash} : empreinte du texte sur lequel la proposition a été rédigée ; elle est
     * périmée dès que le texte courant en a une autre.
     */
    public record Proposal(UUID id, UUID sessionId, String baseHash, String text, String unifiedDiff, String summary,
            Origin origin, UUID conversationId, UUID interviewId, Instant createdAt) {

        public boolean stale(String currentHash) {
            return !baseHash.equals(currentHash);
        }
    }

    private final Map<UUID, Proposal> proposals = new ConcurrentHashMap<>();
    private final TextDiff diff;
    private final IdGenerator ids;
    private final ClockPort clock;

    public TicketTextProposals(TextDiff diff, IdGenerator ids, ClockPort clock) {
        this.diff = diff;
        this.ids = ids;
        this.clock = clock;
    }

    public Proposal propose(UUID sessionId, String base, String text, String summary, Origin origin,
            UUID conversationId, UUID interviewId) {
        purge();
        Proposal p = new Proposal(ids.next(), sessionId, TicketTextEdit.hash(base), text,
                diff.unified(base, text, "Texte actuel", "Proposition"), summary, origin, conversationId, interviewId,
                clock.now());
        proposals.put(p.id(), p);
        return p;
    }

    public Optional<Proposal> find(UUID sessionId, UUID proposalId) {
        purge();
        return Optional.ofNullable(proposals.get(proposalId)).filter(p -> p.sessionId().equals(sessionId));
    }

    public Optional<Proposal> take(UUID sessionId, UUID proposalId) {
        return find(sessionId, proposalId).map(p -> proposals.remove(p.id()));
    }

    public boolean discard(UUID sessionId, UUID proposalId) {
        return take(sessionId, proposalId).isPresent();
    }

    /** Retire les propositions de la story : supprimée, ou rédigée. */
    public void discard(UUID sessionId) {
        proposals.values().removeIf(p -> p.sessionId().equals(sessionId));
    }

    private void purge() {
        Instant limit = clock.now().minus(TTL);
        proposals.values().removeIf(p -> !p.createdAt().isAfter(limit));
    }
}
