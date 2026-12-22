package fr.kawamind.application.specification;

import static org.assertj.core.api.Assertions.assertThat;

import fr.kawamind.domain.jira.TicketTextEdit;
import fr.kawamind.support.FixedClock;
import fr.kawamind.support.SequentialIdGenerator;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** T018 (037, R3) : propositions de texte de ticket, en mémoire, relues par diff. */
class TicketTextProposalsTest {

    final FixedClock clock = new FixedClock();
    final TicketTextProposals store = new TicketTextProposals(
            (before, after, b, a) -> "--- " + b + "\n+++ " + a + "\n-" + before + "\n+" + after,
            new SequentialIdGenerator(), clock);
    final UUID story = UUID.randomUUID();

    @Test
    void proposeAvecDiffEtEmpreinteDeBase() {
        UUID conversation = UUID.randomUUID();
        TicketTextProposals.Proposal p = store.propose(story, "avant", "après", "Ajout",
                TicketTextProposals.Origin.DISCUSSION, conversation, null);
        assertThat(p.unifiedDiff()).startsWith("--- Texte actuel\n+++ Proposition");
        assertThat(p.baseHash()).isEqualTo(TicketTextEdit.hash("avant"));
        assertThat(p.text()).isEqualTo("après");
        assertThat(p.summary()).isEqualTo("Ajout");
        assertThat(p.conversationId()).isEqualTo(conversation);
        assertThat(p.stale(TicketTextEdit.hash("avant"))).isFalse();
        assertThat(p.stale(TicketTextEdit.hash("autre"))).isTrue();
        assertThat(store.find(story, p.id())).contains(p);
    }

    @Test
    void rattacheeASaStoryEtRetirable() {
        TicketTextProposals.Proposal p = store.propose(story, "a", "b", null, TicketTextProposals.Origin.DISCUSSION,
                null, null);
        assertThat(store.find(UUID.randomUUID(), p.id())).isEmpty();
        assertThat(store.take(UUID.randomUUID(), p.id())).isEmpty();
        assertThat(store.discard(story, p.id())).isTrue();
        assertThat(store.find(story, p.id())).isEmpty();
        assertThat(store.discard(story, p.id())).isFalse();
    }

    @Test
    void prendreRetire() {
        TicketTextProposals.Proposal p = store.propose(story, "a", "b", null, TicketTextProposals.Origin.INTERVIEW,
                null, UUID.randomUUID());
        assertThat(store.take(story, p.id())).contains(p);
        assertThat(store.find(story, p.id())).isEmpty();
    }

    @Test
    void expireeAuBoutDeTrenteMinutes() {
        TicketTextProposals.Proposal p = store.propose(story, "a", "b", null, TicketTextProposals.Origin.DISCUSSION,
                null, null);
        clock.advance(Duration.ofMinutes(29));
        assertThat(store.find(story, p.id())).isPresent();
        clock.advance(Duration.ofMinutes(1));
        assertThat(store.find(story, p.id())).isEmpty();
    }

    @Test
    void toutesLesPropositionsDUneStoryRetirees() {
        TicketTextProposals.Proposal p = store.propose(story, "a", "b", null, TicketTextProposals.Origin.DISCUSSION,
                null, null);
        store.discard(story);
        assertThat(store.find(story, p.id())).isEmpty();
    }
}
