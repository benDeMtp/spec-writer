package fr.kawamind.application.specification;

import static org.assertj.core.api.Assertions.assertThat;

import fr.kawamind.application.jira.ImportJiraIssue;
import fr.kawamind.application.knowledge.SessionKnowledge;
import fr.kawamind.domain.consent.ConsentService;
import fr.kawamind.domain.jira.JiraIssue;
import fr.kawamind.domain.jira.LinkedJiraTicket.SyncState;
import fr.kawamind.support.JiraWorld;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** T021 (026, R8) : la v1 d'une story reprise telle quelle est en avance sur le ticket. */
class GenerateLinkedStoryTest {

    @Test
    void laPremiereVersionPasseLeTicketEnAvance() {
        JiraWorld w = new JiraWorld().configureJira().grant(ConsentService.JIRA).grant(ConsentService.COPILOT);
        w.tracker.issues.put("PAY-4", new JiraIssue("PAY-4", "Paiement en ligne",
                "wiki:Les clients doivent pouvoir payer leur panier en ligne par carte bancaire.", JiraWorld.JIRA_T0));
        UUID story = new ImportJiraIssue(w.tracker, w.jira, w.markup, w.llm, w.policy, w.sessions, w.projects,
                w.versions, w.tickets, w.clock, w.ids).asIs("PAY-4").session().id();
        w.llm.drafts.add(JiraWorld.draft("Paiement en ligne"));

        new GenerateSpecification(w.sessions, w.versions, w.llm, w.policy, w.clock, w.ids, "test",
                SessionKnowledge.sheetOnly(w.projects), new OperationRegistry(), null, w.tickets).run(story);

        assertThat(w.tickets.findBySession(story).orElseThrow().syncState()).isEqualTo(SyncState.LOCAL_AHEAD);
        assertThat(w.tickets.findBySession(story).orElseThrow().linkedVersionNumber()).isZero();
    }
}
