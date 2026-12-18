package fr.kawamind.domain.jira;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TicketWatchTest {

    static final UUID S = UUID.randomUUID();
    static final Instant T0 = Instant.parse("2026-12-18T09:00:00Z");
    static final Instant T1 = Instant.parse("2026-12-18T10:00:00Z");
    static final Instant T2 = Instant.parse("2026-12-18T11:00:00Z");

    TicketWatch exchanged() {
        return TicketWatch.start(S, "AGD-42").exchanged("# A\n\nv1", T0, T0);
    }

    @Test
    void unEchangePoseLaReferenceSansChangement() {
        TicketWatch w = exchanged();
        assertThat(w.referenceText()).isEqualTo("# A\n\nv1");
        assertThat(w.jiraText()).isEqualTo("# A\n\nv1");
        assertThat(w.referenceUpdated()).isEqualTo(T0);
        assertThat(w.jiraUpdated()).isEqualTo(T0);
        assertThat(w.pending()).isFalse();
        assertThat(w.referenceKnown()).isTrue();
    }

    @Test
    void unTexteDifferentPoseLeChangementUneFois() {
        TicketWatch changed = exchanged().observed("# A\n\nv2", T1, T1);
        assertThat(changed.pending()).isTrue();
        assertThat(changed.changedAt()).isEqualTo(T1);
        assertThat(changed.jiraText()).isEqualTo("# A\n\nv2");
        TicketWatch again = changed.observed("# A\n\nv3", T2, T2);
        assertThat(again.changedAt()).isEqualTo(T1);
        assertThat(again.jiraText()).isEqualTo("# A\n\nv3");
        assertThat(again.checkedAt()).isEqualTo(T2);
    }

    @Test
    void retourALaReferenceEffaceLeChangement() {
        TicketWatch back = exchanged().observed("# A\n\nv2", T1, T1).observed("# A\n\nv1", T2, T2);
        assertThat(back.pending()).isFalse();
        assertThat(back.jiraUpdated()).isEqualTo(T2);
    }

    @Test
    void referenceInconnueToutTexteEstUnChangement() {
        TicketWatch unknown = TicketWatch.start(S, "AGD-42").observed("# A\n\nv1", T1, T1);
        assertThat(unknown.referenceKnown()).isFalse();
        assertThat(unknown.pending()).isTrue();
    }

    @Test
    void unNouvelEchangeEffaceLeChangement() {
        TicketWatch w = exchanged().observed("# A\n\nv2", T1, T1).exchanged("# A\n\nv2", T1, T2);
        assertThat(w.pending()).isFalse();
        assertThat(w.referenceText()).isEqualTo("# A\n\nv2");
    }
}
