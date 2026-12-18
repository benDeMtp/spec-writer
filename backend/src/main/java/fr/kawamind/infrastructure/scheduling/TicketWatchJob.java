package fr.kawamind.infrastructure.scheduling;

import fr.kawamind.application.jira.WatchTickets;
import io.quarkus.scheduler.Scheduled;
import io.quarkus.scheduler.Scheduled.ConcurrentExecution;
import io.smallrye.common.annotation.RunOnVirtualThread;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * Relecture rapprochée des tickets en travail (035, research.md R4), indépendante de la
 * synchronisation complète de la 017 : la tâche planifiée ne décide rien, {@link WatchTickets}
 * choisit les tickets et les relit par lots.
 */
@ApplicationScoped
public class TicketWatchJob {

    public static final String IDENTITY = "ticket-watch";

    @Inject
    WatchTickets watchTickets;

    @Scheduled(identity = IDENTITY, every = "${specwriter.jira.watch.every}",
            delayed = "${specwriter.jira.watch.delayed}", concurrentExecution = ConcurrentExecution.SKIP)
    @RunOnVirtualThread
    void tick() {
        watchTickets.tick();
    }
}
