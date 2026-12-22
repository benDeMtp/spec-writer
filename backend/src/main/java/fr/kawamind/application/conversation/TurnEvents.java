package fr.kawamind.application.conversation;

import fr.kawamind.domain.conversation.CitedSource;
import fr.kawamind.domain.conversation.MessageState;
import fr.kawamind.domain.conversation.SearchStep;
import fr.kawamind.domain.conversation.Thinking;
import fr.kawamind.domain.port.ClockPort;
import fr.kawamind.application.sources.PerimeterView;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Événements d'un tour de l'agent, en mémoire (010, research.md R2) : un abonné reçoit d'abord tout
 * ce qui a déjà été produit, puis la suite ; un rechargement de l'écran ne perd rien. Un tour est
 * oublié 10 minutes après sa fin.
 */
public class TurnEvents {

    static final Duration KEEP = Duration.ofMinutes(10);

    /** Ce que reçoit l'écran pendant un tour. */
    public sealed interface Event {

        /** Début du tour, pour le chronomètre d'un écran qui se rattache en cours de route. */
        record Started(Instant at) implements Event {
        }

        record Step(SearchStep step) implements Event {
        }

        /** Morceau de la réponse ; le texte n'apparaît jamais dans {@link #toString()}. */
        record Delta(String text) implements Event {

            @Override
            public String toString() {
                return "Delta[" + text.length() + " caractères]";
            }
        }

        /** L'agent passe à une autre tâche : résumer sa mémoire, choisir une recherche, rédiger. */
        record Stage(Thinking.Stage stage) implements Event {
        }

        /** Morceau de la réflexion du modèle, pour la tâche en cours ; jamais dans {@link #toString()}. */
        record Reasoning(String text) implements Event {

            @Override
            public String toString() {
                return "Reasoning[" + text.length() + " caractères]";
            }
        }

        record Sources(List<CitedSource> sources) implements Event {
        }

        /**
         * Analyse de périmètre (013), publiée après le recensement puis une fois qualifiée, avec le
         * même ordinal ; ni terme ni extrait dans {@link #toString()}.
         */
        record Perimeter(PerimeterView analysis) implements Event {

            @Override
            public String toString() {
                return "Perimeter[" + analysis.ordinal() + ", " + analysis.modules().size() + " module(s)]";
            }
        }

        /** Compactage de la mémoire : commencé, fini, ou en échec (la réponse continue). */
        record Memory(ConversationHistory.Phase phase) implements Event {
        }

        /**
         * {@code durationMs} : durée du tour, de l'envoi de la question à la fin de la réponse. Pour
         * une proposition (011) : {@code proposalId} quand une version est proposée, sinon
         * {@code unchanged} et sa raison.
         */
        record Done(MessageState state, boolean historyTruncated, long durationMs, UUID proposalId, boolean unchanged,
                String reason, ProposalKind proposalKind) implements Event {

            public Done(MessageState state, boolean historyTruncated, long durationMs) {
                this(state, historyTruncated, durationMs, null, false, null);
            }

            /** Proposition d'une nouvelle version de la spécification (011). */
            public Done(MessageState state, boolean historyTruncated, long durationMs, UUID proposalId,
                    boolean unchanged, String reason) {
                this(state, historyTruncated, durationMs, proposalId, unchanged, reason,
                        proposalId == null ? null : ProposalKind.SPECIFICATION);
            }
        }

        /** Ce que la proposition d'un tour modifie : la spécification, ou le texte du ticket (037). */
        enum ProposalKind {
            SPECIFICATION, TICKET_TEXT
        }

        record Error(String code, String userMessage) implements Event {
        }

        default boolean last() {
            return this instanceof Done || this instanceof Error;
        }
    }

    /** Abonnement à fermer quand l'écran se déconnecte. */
    public interface Subscription extends AutoCloseable {

        boolean finished();

        @Override
        void close();
    }

    /** Nature d'un tour : réponse de l'agent (010) ou proposition d'une nouvelle version (011). */
    public enum Kind { AGENT_REPLY, REVISION }

    /** Tour en cours, pour la liste des travaux interrompus par Quitter (019, research.md R4). */
    public record OpenTurn(UUID turnId, Kind kind, UUID conversationId) {
    }

    private static final class Turn {
        final Kind kind;
        final UUID conversationId;
        final List<Event> events = new ArrayList<>();
        final List<Consumer<Event>> listeners = new CopyOnWriteArrayList<>();
        volatile boolean cancelled;
        Instant finishedAt;

        Turn(Kind kind, UUID conversationId) {
            this.kind = kind;
            this.conversationId = conversationId;
        }
    }

    private final Map<UUID, Turn> turns = new ConcurrentHashMap<>();
    private final ClockPort clock;

    public TurnEvents(ClockPort clock) {
        this.clock = clock;
    }

    public void open(UUID turnId, Kind kind, UUID conversationId) {
        purge();
        turns.put(turnId, new Turn(kind, conversationId));
    }

    /** Tours ouverts et pas encore finis. */
    public List<OpenTurn> openTurns() {
        List<OpenTurn> open = new ArrayList<>();
        turns.forEach((id, turn) -> {
            synchronized (turn) {
                if (turn.finishedAt == null) {
                    open.add(new OpenTurn(id, turn.kind, turn.conversationId));
                }
            }
        });
        return open;
    }

    /** Annule tous les tours ouverts : chacun s'arrête comme par « Arrêter » (019, Quitter). */
    public void cancelAll() {
        turns.values().forEach(turn -> turn.cancelled = true);
    }

    public void publish(UUID turnId, Event event) {
        Turn turn = turns.get(turnId);
        if (turn == null) {
            return;
        }
        // sous le verrou du tour : un abonné reçoit le rejeu puis le direct, dans l'ordre
        synchronized (turn) {
            turn.events.add(event);
            if (event.last()) {
                turn.finishedAt = clock.now();
            }
            turn.listeners.forEach(l -> deliver(turn, l, event));
        }
    }

    /**
     * Un écran dont le flux casse (onglet fermé, réponse déjà terminée) est retiré : son erreur ne
     * doit jamais interrompre le tour qui publie.
     */
    private static void deliver(Turn turn, Consumer<Event> listener, Event event) {
        try {
            listener.accept(event);
        } catch (RuntimeException e) {
            turn.listeners.remove(listener);
        }
    }

    /** Rejoue les événements déjà produits puis transmet la suite ; vide si le tour est inconnu ou oublié. */
    public Optional<Subscription> subscribe(UUID turnId, Consumer<Event> listener) {
        Turn turn = turns.get(turnId);
        if (turn == null) {
            return Optional.empty();
        }
        synchronized (turn) {
            turn.listeners.add(listener);
            for (Event past : List.copyOf(turn.events)) {
                deliver(turn, listener, past);
            }
        }
        return Optional.of(new Subscription() {
            @Override
            public boolean finished() {
                return turn.finishedAt != null;
            }

            @Override
            public void close() {
                turn.listeners.remove(listener);
            }
        });
    }

    public void cancel(UUID turnId) {
        Turn turn = turns.get(turnId);
        if (turn != null) {
            turn.cancelled = true;
        }
    }

    public boolean cancelled(UUID turnId) {
        Turn turn = turns.get(turnId);
        return turn != null && turn.cancelled;
    }

    private void purge() {
        Instant limit = clock.now().minus(KEEP);
        turns.values().removeIf(t -> t.finishedAt != null && t.finishedAt.isBefore(limit));
    }
}
