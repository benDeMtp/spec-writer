package fr.kawamind.application.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.kawamind.application.jira.GetJiraIssue;
import fr.kawamind.application.jira.JiraScope;
import fr.kawamind.application.session.ChangeStatus;
import fr.kawamind.domain.agent.AgentAccess;
import fr.kawamind.domain.agent.AgentOperation;
import fr.kawamind.domain.consent.ConsentService;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.jira.IssueFilters;
import fr.kawamind.domain.jira.IssueSort;
import fr.kawamind.domain.jira.IssueTrackerException.Kind;
import fr.kawamind.domain.jira.JiraIssue;
import fr.kawamind.domain.jira.ListedIssue;
import fr.kawamind.domain.knowledge.KnowledgeItem;
import fr.kawamind.domain.port.ListedIssues;
import fr.kawamind.domain.project.Project;
import fr.kawamind.domain.session.ImplementationStatus;
import fr.kawamind.domain.session.Session;
import fr.kawamind.domain.session.StatusMapping;
import fr.kawamind.support.InMemoryAgentAccess;
import fr.kawamind.support.InMemoryKnowledgeIndex;
import fr.kawamind.support.JiraWorld;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** T008 (034, US1, research R4) : un ticket non repris se lit par sa clé, sans rien créer. */
class GetFeatureTicketTest {

    static final UUID P = Project.DEFAULT_ID;
    static final Instant T = Instant.parse("2026-12-18T09:00:00Z");

    final JiraWorld w = new JiraWorld().configureJira().grant(ConsentService.JIRA);
    final InMemoryAgentAccess access = new InMemoryAgentAccess();
    final AgentJournal journal = new AgentJournal(access, w.clock, w.ids);
    final InMemoryKnowledgeIndex index = new InMemoryKnowledgeIndex();
    final List<ListedIssue> served = new ArrayList<>();
    final ListedIssues listed = new ListedIssues() {
        @Override
        public List<ListedIssue> page(UUID projectId, IssueSort sort, int offset, int limit) {
            return served;
        }

        @Override
        public List<ListedIssue> page(UUID projectId, IssueSort sort, IssueFilters filters, int offset, int limit) {
            return served;
        }

        @Override
        public int count(UUID projectId) {
            return served.size();
        }
    };
    GetFeature get;
    String longText;

    @BeforeEach
    void setUp() {
        AgentFeatures features = new AgentFeatures(w.projects, w.jira, w.tickets, listed, index, JiraScope.OPEN,
                p -> StatusMapping.NONE);
        get = new GetFeature(w.sessions, w.versions, w.tickets, new FeatureKnowledge(w.projects, index), journal, null,
                index, w.ticketLinks).withTickets(features, new GetJiraIssue(w.tracker, w.jira, w.markup));
        longText = "Les commerciaux relancent les devis expirés. ".repeat(250);
        w.tracker.issues.put("PROJ-42", new JiraIssue("PROJ-42", "Relances des devis", "wiki:" + longText, T));
        index.save(KnowledgeItem.ticket(P, "PROJ-42", "Relances des devis", "Texte coupé de l'index", "À faire", "new",
                "Story", T, T), null, null);
        served.add(new ListedIssue("PROJ-42", "Relances des devis", "À faire", "new", T, ListedIssue.Sync.UNLINKED,
                null));
    }

    @Test
    void unTicketNonReprisSeLitParSaCle() {
        GetFeature.FeatureContent content = get.run("Claude Code", "c-1", "PROJ-42");

        assertThat(content.id()).isEqualTo("PROJ-42");
        assertThat(content.source()).isEqualTo(ListFeatures.Source.TICKET);
        assertThat(content.title()).isEqualTo("Relances des devis");
        assertThat(content.markdown()).startsWith("# Relances des devis\n\n").contains(longText.strip());
        assertThat(content.markdown().length()).isGreaterThan(8_000);
        assertThat(content.status()).isEqualTo(ImplementationStatus.READY);
        assertThat(content.trackerStatus()).isEqualTo("À faire");
        assertThat(content.written()).isFalse();
        assertThat(content.version()).isZero();
        assertThat(content.jiraIssueKey()).isEqualTo("PROJ-42");
        assertThat(content.jiraTicket().issueType()).isEqualTo("Story");
        assertThat(content.tasks()).isEmpty();
        assertThat(content.readProblem()).isNull();
        // une lecture ne crée rien ; elle est journalisée avec la clé
        assertThat(w.sessions.list()).isEmpty();
        assertThat(access.entries).extracting(AgentAccess::operation).containsExactly(AgentOperation.GET_FEATURE);
        assertThat(access.entries.getFirst().taskKey()).isEqualTo("PROJ-42");
    }

    @Test
    void jiraInjoignableLeTexteDeLIndex() {
        w.tracker.failure = Kind.UNREACHABLE;
        GetFeature.FeatureContent content = get.run("Claude Code", "c-1", "PROJ-42");
        assertThat(content.markdown()).isEqualTo("# Relances des devis\n\nTexte coupé de l'index");
        assertThat(content.readProblem()).isEqualTo("JIRA_UNREACHABLE");
    }

    @Test
    void uneStoryLieeSeLitParSaCleCommeParSonIdentifiant() {
        Session story = w.generatedSession();
        new ChangeStatus(w.sessions, w.clock).run(story.id(), ImplementationStatus.READY, false);
        w.link(story, "PROJ-7", "d");
        GetFeature.FeatureContent byKey = get.run("Claude Code", "c-1", "PROJ-7");
        GetFeature.FeatureContent byId = get.run("Claude Code", "c-1", story.id().toString());
        assertThat(byKey).isEqualTo(byId);
        assertThat(byKey.id()).isEqualTo(story.id().toString());
        assertThat(byKey.source()).isEqualTo(ListFeatures.Source.STORY);
    }

    @Test
    void cleInconnue() {
        assertThatThrownBy(() -> get.run("Claude Code", "c-1", "PROJ-404")).isInstanceOfSatisfying(
                DomainException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
    }
}
