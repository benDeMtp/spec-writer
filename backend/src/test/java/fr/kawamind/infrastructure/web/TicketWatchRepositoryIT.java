package fr.kawamind.infrastructure.web;

import static fr.kawamind.support.LocalApi.api;
import static org.assertj.core.api.Assertions.assertThat;

import fr.kawamind.domain.agent.AgentFeatureRead;
import fr.kawamind.domain.jira.TicketWatch;
import fr.kawamind.domain.port.AgentFeatureReads;
import fr.kawamind.domain.port.TicketWatchRepository;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** T004 (035) : {@code ticket_watch} et {@code agent_feature_read} (V45). */
@QuarkusTest
@org.junit.jupiter.api.parallel.Isolated
class TicketWatchRepositoryIT {

    static final Instant T0 = Instant.parse("2026-12-18T09:00:00Z");
    static final Instant T1 = Instant.parse("2026-12-18T10:00:00Z");

    @Inject
    TicketWatchRepository watches;
    @Inject
    AgentFeatureReads reads;

    @Test
    void ecritRelitEtSuitLaSuppressionDeLaStory() {
        SessionResourceIT.copilotConsent(true);
        String id = SessionResourceIT.create("IT-OK surveillance").getString("id");
        UUID session = UUID.fromString(id);
        TicketWatch w = TicketWatch.start(session, "WAT-1").exchanged("# A\n\nv1", T0, T0).observed("# A\n\nv2", T1, T1);
        watches.save(w);
        assertThat(watches.find(session)).contains(w);
        watches.save(w.exchanged("# A\n\nv2", T1, T1));
        assertThat(watches.find(session).orElseThrow().pending()).isFalse();
        assertThat(watches.all()).extracting(TicketWatch::sessionId).contains(session);

        api().delete("/api/sessions/" + id).then().statusCode(204);
        assertThat(watches.find(session)).isEmpty();
    }

    @Test
    void lecturesParConnexion() {
        String key = "WAT-" + System.nanoTime();
        reads.save(new AgentFeatureRead("1-1", key, "# A", T0));
        reads.save(new AgentFeatureRead("1-1", key, "# B", T1));
        assertThat(reads.find("1-1", key)).contains(new AgentFeatureRead("1-1", key, "# B", T1));
        assertThat(reads.find("2-2", key)).isEmpty();
        assertThat(reads.readSince(T1)).contains(key);
        reads.purgeBefore(T1.plusSeconds(1));
        assertThat(reads.find("1-1", key)).isEmpty();
    }
}
