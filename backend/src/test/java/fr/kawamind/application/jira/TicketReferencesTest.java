package fr.kawamind.application.jira;

import static org.assertj.core.api.Assertions.assertThat;

import fr.kawamind.domain.jira.JiraIssue;
import fr.kawamind.domain.jira.TicketWatch;
import fr.kawamind.support.JiraWorld;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** T005 (035, R3) : chaque échange avec Jira pose le texte de référence. */
class TicketReferencesTest {

    final JiraWorld w = new JiraWorld();
    final TicketReferences references = new TicketReferences(w.watches, w.markup, w.clock);
    final UUID story = UUID.randomUUID();

    @Test
    void lEchangePoseLaReferenceEtEffaceLeChangement() {
        Instant t1 = JiraWorld.JIRA_T0.plusSeconds(60);
        w.watches.save(TicketWatch.start(story, "AGD-42").exchanged("# A\n\nv1", JiraWorld.JIRA_T0, JiraWorld.JIRA_T0)
                .observed("# A\n\nv2", t1, t1));

        references.exchanged(story, new JiraIssue("AGD-42", "Relances", "wiki:Le commercial relance.", t1), "u");

        TicketWatch w2 = w.watches.find(story).orElseThrow();
        assertThat(w2.referenceText()).isEqualTo("# Relances\n\nLe commercial relance.");
        assertThat(w2.jiraText()).isEqualTo(w2.referenceText());
        assertThat(w2.referenceUpdated()).isEqualTo(t1);
        assertThat(w2.pending()).isFalse();
        assertThat(w2.checkedAt()).isEqualTo(w.clock.now());
    }

    @Test
    void premierEchangeCreeLaLigne() {
        references.exchanged(story, new JiraIssue("AGD-43", "Titre", null, JiraWorld.JIRA_T0), "u");
        assertThat(w.watches.find(story).orElseThrow().referenceText()).isEqualTo("# Titre");
        assertThat(w.watches.find(story).orElseThrow().issueKey()).isEqualTo("AGD-43");
    }

    @Test
    void sansDepotRienNEstEcrit() {
        new TicketReferences(null, w.markup, w.clock).exchanged(story,
                new JiraIssue("AGD-43", "Titre", null, JiraWorld.JIRA_T0), "u");
        assertThat(w.watches.rows).isEmpty();
    }
}
