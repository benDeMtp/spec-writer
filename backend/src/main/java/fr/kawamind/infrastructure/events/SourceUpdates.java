package fr.kawamind.infrastructure.events;

import fr.kawamind.domain.sync.SourceUpdated;
import fr.kawamind.domain.sync.TicketChanged;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.operators.multi.processors.BroadcastProcessor;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Sources mises à jour et tickets modifiés dans Jira (035), diffusés à tous les onglets abonnés (017, research.md R5) : les 50
 * dernières restent en mémoire pour un onglet qui se reconnecte avec {@code Last-Event-ID}.
 */
@ApplicationScoped
public class SourceUpdates {

    static final int BACKLOG = 50;

    private final BroadcastProcessor<Object> live = BroadcastProcessor.create();
    private final Deque<Object> backlog = new ArrayDeque<>();

    /** Après la validation de la transaction, s'il y en a une ; sinon aussitôt. */
    void on(@Observes(during = TransactionPhase.AFTER_SUCCESS) SourceUpdated event) {
        add(event);
    }

    /** 035 (R5) : ticket d'une story liée modifié dans Jira. */
    void on(@Observes(during = TransactionPhase.AFTER_SUCCESS) TicketChanged event) {
        add(event);
    }

    private void add(Object event) {
        synchronized (backlog) {
            backlog.addLast(event);
            while (backlog.size() > BACKLOG) {
                backlog.removeFirst();
            }
        }
        live.onNext(event);
    }

    /** Événements publiés après {@code lastEventId}, encore en mémoire ; rien pour un identifiant inconnu. */
    public List<Object> after(String lastEventId) {
        if (lastEventId == null || lastEventId.isBlank()) {
            return List.of();
        }
        List<Object> out = new ArrayList<>();
        boolean found = false;
        synchronized (backlog) {
            for (Object e : backlog) {
                if (found) {
                    out.add(e);
                } else if (id(e).equals(lastEventId)) {
                    found = true;
                }
            }
        }
        return out;
    }

    /** Identifiant d'un événement, rendu dans {@code id:} du flux SSE. */
    public static String id(Object event) {
        return switch (event) {
            case SourceUpdated s -> s.id().toString();
            case TicketChanged t -> t.id().toString();
            default -> throw new IllegalArgumentException("événement inconnu : " + event);
        };
    }

    public Multi<Object> stream() {
        return live;
    }
}
