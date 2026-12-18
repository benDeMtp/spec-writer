package fr.kawamind.application.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.kawamind.application.jira.JiraScope;
import fr.kawamind.domain.consent.ConsentService;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.jira.IssueFilters;
import fr.kawamind.domain.jira.IssueSort;
import fr.kawamind.domain.jira.JiraLabel;
import fr.kawamind.domain.jira.LinkedJiraTicket;
import fr.kawamind.domain.jira.ListedIssue;
import fr.kawamind.domain.knowledge.KnowledgeItem;
import fr.kawamind.domain.port.ListedIssues;
import fr.kawamind.domain.project.Project;
import fr.kawamind.domain.session.ImplementationStatus;
import fr.kawamind.domain.session.StatusMapping;
import fr.kawamind.support.InMemoryKnowledgeIndex;
import fr.kawamind.support.JiraWorld;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** T004, T014 (034, research R1, R3, R5) : une feature désignée par un UUID ou une clé Jira ; import implicite. */
class AgentFeatureRefTest {

    static final UUID P = Project.DEFAULT_ID;
    static final Instant T = Instant.parse("2026-12-18T09:00:00Z");

    final JiraWorld w = new JiraWorld().configureJira().grant(ConsentService.JIRA);
    final InMemoryKnowledgeIndex index = new InMemoryKnowledgeIndex();
    /** Ce que rend la vue Jira de l'index : premier niveau, label, non repris, non terminés. */
    final List<ListedIssue> served = new ArrayList<>();
    final List<IssueFilters> asked = new ArrayList<>();
    final ListedIssues listed = new ListedIssues() {
        @Override
        public List<ListedIssue> page(UUID projectId, IssueSort sort, int offset, int limit) {
            return served;
        }

        @Override
        public List<ListedIssue> page(UUID projectId, IssueSort sort, IssueFilters filters, int offset, int limit) {
            asked.add(filters);
            return P.equals(projectId) ? served : List.of();
        }

        @Override
        public int count(UUID projectId) {
            return served.size();
        }
    };
    AgentFeatures features;

    @BeforeEach
    void setUp() {
        features = new AgentFeatures(w.projects, w.jira, w.tickets, listed, index,
                new JiraScope(w.jiraLabels, w.ticketLabels, w.tickets, w.sessions), p -> StatusMapping.NONE);
    }

    ListedIssue ticket(String key, String status, String category) {
        index.save(KnowledgeItem.ticket(P, key, "Ticket " + key, "Texte de " + key, status, category, "Story", T, T),
                null, null);
        ListedIssue issue = new ListedIssue(key, "Ticket " + key, status, category, T, ListedIssue.Sync.UNLINKED, null);
        served.add(issue);
        return issue;
    }

    @Test
    void unUuidDesigneUneStory() {
        UUID id = UUID.randomUUID();
        assertThat(features.resolve(id.toString())).isEqualTo(new AgentFeatures.Story(id));
    }

    @Test
    void laCleDUnTicketLieDesigneSaStory() {
        UUID session = UUID.randomUUID();
        w.tickets.save(LinkedJiraTicket.asIs(session, "PROJ-7", "https://jira/browse/PROJ-7", "Story", T, null, "x", T));
        assertThat(features.resolve("PROJ-7")).isEqualTo(new AgentFeatures.Story(session));
    }

    @Test
    void laCleDUnTicketServiDesigneLeTicket() {
        ListedIssue issue = ticket("PROJ-8", "À faire", "new");
        AgentFeatures.Ref ref = features.resolve("PROJ-8");
        assertThat(ref).isEqualTo(new AgentFeatures.Ticket(P, issue, ImplementationStatus.READY));
        // la vue est lue sans les terminés, sur les tickets non repris
        assertThat(asked).allSatisfy(f -> {
            assertThat(f.done()).isFalse();
            assertThat(f.unlinked()).isTrue();
        });
    }

    @Test
    void seulsLesTicketsPretsOuEnCoursSontServis() {
        ticket("PROJ-1", "À faire", "new");
        ticket("PROJ-2", "En cours", "indeterminate");
        ticket("PROJ-3", "Terminé", "done");
        assertThat(features.served(P, false)).extracting(t -> t.issue().key()).containsExactly("PROJ-1", "PROJ-2");
        features = new AgentFeatures(w.projects, w.jira, w.tickets, listed, index, JiraScope.OPEN,
                p -> StatusMapping.of(List.of(), List.of(), List.of("En cours")));
        assertThat(features.served(P, false)).extracting(t -> t.issue().key()).containsExactly("PROJ-1");
    }

    @Test
    void ticketInconnuTermineOuSousTache() {
        index.save(KnowledgeItem.ticket(P, "PROJ-9", "Fini", "", "Terminé", "done", "Story", T, T), null, null);
        refused("PROJ-9", ErrorCode.NOT_FOUND);
        refused("PROJ-404", ErrorCode.NOT_FOUND);
        refused("AUTRE-1", ErrorCode.NOT_FOUND);
        refused("pas une clé", ErrorCode.NOT_FOUND);
    }

    @Test
    void ticketHorsDuLabel() {
        w.jiraLabels.save(P, JiraLabel.of("spec-writer"), T);
        index.save(KnowledgeItem.ticket(P, "PROJ-5", "Hors label", "", "À faire", "new", "Story", T, T), null, null);
        refused("PROJ-5", ErrorCode.NOT_IN_JIRA_SCOPE);
    }

    @Test
    void sansJiraAucunTicket() {
        JiraWorld bare = new JiraWorld();
        features = new AgentFeatures(bare.projects, bare.jira, bare.tickets, listed, index, JiraScope.OPEN,
                p -> StatusMapping.NONE);
        ticket("PROJ-1", "À faire", "new");
        assertThat(features.served(P, false)).isEmpty();
        refused("PROJ-1", ErrorCode.NOT_FOUND);
    }

    final fr.kawamind.support.InMemoryAgentAccess access = new fr.kawamind.support.InMemoryAgentAccess();

    AgentFeatures importing() {
        fr.kawamind.application.jira.ImportJiraIssue importer = new fr.kawamind.application.jira.ImportJiraIssue(
                w.tracker, w.jira, w.markup, w.llm, w.policy, w.sessions, w.projects, w.versions, w.tickets, w.clock,
                w.ids, fr.kawamind.application.knowledge.SessionKnowledge.sheetOnly(w.projects),
                new fr.kawamind.application.jira.JiraLabelling(w.jiraLabels, w.ticketLabels, w.tracker),
                new fr.kawamind.support.InMemoryTechnicalIssueTypes());
        w.tracker.issues.put("PROJ-8", new fr.kawamind.domain.jira.JiraIssue("PROJ-8", "Ticket PROJ-8",
                "wiki:Les commerciaux relancent automatiquement les devis expirés depuis plus de trente jours.", T));
        return features.withImport(importer, new AgentJournal(access, w.clock, w.ids));
    }

    @Test
    void ecrireSurUnTicketLImporteTelQuelUneFois() {
        ticket("PROJ-8", "À faire", "new");
        AgentFeatures writing = importing();
        UUID story = writing.story("Claude Code", "PROJ-8");

        assertThat(w.sessions.find(story)).hasValueSatisfying(s -> assertThat(s.projectId()).isEqualTo(P));
        assertThat(w.tickets.findBySession(story)).hasValueSatisfying(t -> assertThat(t.issueKey()).isEqualTo("PROJ-8"));
        assertThat(access.entries).singleElement().satisfies(e -> {
            assertThat(e.operation()).isEqualTo(fr.kawamind.domain.agent.AgentOperation.IMPORT_TICKET);
            assertThat(e.agentName()).isEqualTo("Claude Code");
            assertThat(e.sessionId()).isEqualTo(story);
            assertThat(e.taskKey()).isEqualTo("PROJ-8");
        });
        // ensuite, la clé désigne la story : aucun second import
        served.clear();
        assertThat(writing.story("Claude Code", "PROJ-8")).isEqualTo(story);
        assertThat(writing.story("Claude Code", story.toString())).isEqualTo(story);
        assertThat(access.entries).hasSize(1);
        assertThat(w.sessions.list()).hasSize(1);
    }

    @Test
    void deuxEcrituresSimultaneesUneSeuleStory() throws Exception {
        ticket("PROJ-8", "À faire", "new");
        AgentFeatures writing = importing();
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            java.util.concurrent.CountDownLatch go = new java.util.concurrent.CountDownLatch(1);
            java.util.concurrent.Callable<UUID> write = () -> {
                go.await();
                return writing.story("Agent", "PROJ-8");
            };
            var a = pool.submit(write);
            var b = pool.submit(write);
            go.countDown();
            assertThat(a.get()).isEqualTo(b.get());
        } finally {
            pool.shutdown();
        }
        assertThat(w.sessions.list()).hasSize(1);
    }

    @Test
    void importImpossibleRienNEstCree() {
        ticket("PROJ-8", "À faire", "new");
        AgentFeatures writing = importing();
        w.tracker.failure = fr.kawamind.domain.jira.IssueTrackerException.Kind.UNREACHABLE;
        assertThatThrownBy(() -> writing.story("Claude Code", "PROJ-8")).isInstanceOfSatisfying(DomainException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.JIRA_UNREACHABLE));
        assertThat(w.sessions.list()).isEmpty();
        assertThat(access.entries).isEmpty();
    }

    void refused(String featureId, ErrorCode code) {
        assertThatThrownBy(() -> features.resolve(featureId)).isInstanceOfSatisfying(DomainException.class,
                e -> assertThat(e.code()).isEqualTo(code));
    }
}
