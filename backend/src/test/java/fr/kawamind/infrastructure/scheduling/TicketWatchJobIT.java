package fr.kawamind.infrastructure.scheduling;

import static org.assertj.core.api.Assertions.assertThat;

import fr.kawamind.domain.agent.AgentFeatureRead;
import fr.kawamind.domain.port.AgentFeatureReads;
import io.quarkus.scheduler.Scheduler;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** T010 (035, R4) : la tâche planifiée passe le cycle de surveillance, qui purge les lectures anciennes. */
@QuarkusTest
@TestProfile(TicketWatchJobIT.SchedulerOn.class)
@org.junit.jupiter.api.parallel.Isolated
class TicketWatchJobIT {

    /** Le scheduler, coupé en test, est réactivé avec un réveil rapide. */
    public static class SchedulerOn implements QuarkusTestProfile {
        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of("quarkus.scheduler.enabled", "true", "specwriter.jira.watch.every", "1s",
                    "specwriter.jira.watch.delayed", "1s");
        }
    }

    @Inject
    Scheduler scheduler;
    @Inject
    AgentFeatureReads reads;

    @Test
    void leCycleTourneSansAttendre() throws Exception {
        assertThat(scheduler.getScheduledJobs()).extracting(j -> j.getId()).contains(TicketWatchJob.IDENTITY);
        String connection = "it-" + UUID.randomUUID();
        reads.save(new AgentFeatureRead(connection, "OLD-1", "# x", Instant.now().minus(Duration.ofDays(8))));
        long deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();
        while (reads.find(connection, "OLD-1").isPresent() && System.nanoTime() < deadline) {
            Thread.sleep(200);
        }
        assertThat(reads.find(connection, "OLD-1")).isEmpty();
    }
}
