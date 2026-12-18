package fr.kawamind.application.jira;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.kawamind.domain.agent.AgentFeatureRead;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.jira.IssueTrackerException;
import fr.kawamind.domain.jira.JiraIssue;
import fr.kawamind.domain.jira.LinkedJiraTicket;
import fr.kawamind.domain.jira.TicketWatch;
import fr.kawamind.domain.jira.TrackedIssue;
import fr.kawamind.domain.session.Implementation;
import fr.kawamind.domain.session.ImplementationStatus;
import fr.kawamind.domain.session.Session;
import fr.kawamind.domain.sync.TicketChanged;
import fr.kawamind.domain.task.Basis;
import fr.kawamind.domain.task.Holder;
import fr.kawamind.domain.task.SpecTask;
import fr.kawamind.domain.task.TaskOrigin;
import fr.kawamind.support.InMemoryTasks;
import fr.kawamind.support.JiraWorld;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** T007, T019 (035, research R4) : tickets en travail, cycle de surveillance, relecture et intégration. */
class WatchTicketsTest {

    final JiraWorld w = new JiraWorld().configureJira().grant(fr.kawamind.domain.consent.ConsentService.JIRA);
    final InMemoryTasks tasks = new InMemoryTasks();
    final List<TicketChanged> events = new ArrayList<>();
    WatchTickets watch;
    Session story;

    @BeforeEach
    void setUp() {
        TicketReferences references = new TicketReferences(w.watches, w.markup, w.clock);
        watch = new WatchTickets(w.tickets, w.watches, w.sessions, w.versions, tasks, w.featureReads, w.tracker, w.jira,
                references, (before, after, l1, l2) -> "--- " + l1 + "\n+++ " + l2 + "\n-" + before + "\n+" + after,
                events::add, w.clock, w.ids);
        story = w.generatedSession();
        w.link(story, "PROJ-5", "wiki:v1");
        references.exchanged(story.id(), w.tracker.issues.get("PROJ-5"), "u");
    }

    void jira(String key, String wiki, Instant updated) {
        JiraIssue old = w.tracker.issues.get(key);
        w.tracker.issues.put(key, new JiraIssue(key, old.summary(), wiki, updated));
        w.tracker.tracked.put(key, new TrackedIssue(key, old.summary(), wiki, "À faire", "new", "Story", updated,
                List.of(), List.of()));
    }

    Session other(String key, Duration age) {
        w.clock.advance(age.negated());
        Session s = w.generatedSession();
        w.clock.advance(age);
        w.link(s, key, "wiki:x");
        return s;
    }

    @Test
    void ticketsEnTravail() {
        Session old = other("PROJ-6", Duration.ofHours(30));
        Session inProgress = other("PROJ-7", Duration.ofHours(30));
        w.sessions.saveImplementation(inProgress.id(), new Implementation(ImplementationStatus.IN_PROGRESS, null, null));
        Session held = other("PROJ-8", Duration.ofHours(30));
        tasks.replaceAll(held.id(), List.of(SpecTask.proposed(UUID.randomUUID(), held.id(), 0, "t", "o",
                Basis.useCase("UC-01"), TaskOrigin.PROPOSED, List.of()).created("PROJ-80")
                .started(new Holder("1-1", "codex", w.clock.now()), false)));
        Session read = other("PROJ-9", Duration.ofHours(30));
        w.featureReads.save(new AgentFeatureRead("1-1", "PROJ-9", "# x", w.clock.now().minus(Duration.ofMinutes(30))));
        Session done = other("PROJ-10", Duration.ofMinutes(5));
        w.sessions.saveImplementation(done.id(), new Implementation(ImplementationStatus.IMPLEMENTED, null, null));

        assertThat(watch.worked()).extracting(LinkedJiraTicket::issueKey)
                .containsExactlyInAnyOrder("PROJ-5", "PROJ-7", "PROJ-8", "PROJ-9")
                .doesNotContain("PROJ-6", "PROJ-10");
        assertThat(old).isNotNull();
    }

    @Test
    void unChangementDeTexteEstSignaleUneFois() {
        Instant t1 = JiraWorld.JIRA_T0.plusSeconds(600);
        jira("PROJ-5", "wiki:v2", t1);
        watch.tick();
        WatchTickets.View v = watch.view(story.id());
        assertThat(v.pending()).isTrue();
        assertThat(v.referenceKnown()).isTrue();
        assertThat(v.diff()).contains("-# Réserver une salle\n\nv1").contains("+# Réserver une salle\n\nv2");
        assertThat(v.jiraText()).endsWith("v2");
        assertThat(events).singleElement().satisfies(e -> {
            assertThat(e.issueKey()).isEqualTo("PROJ-5");
            assertThat(e.sessionId()).isEqualTo(story.id());
        });
        // même date : aucune lecture détaillée, aucun nouvel événement
        w.tracker.calls.clear();
        watch.tick();
        assertThat(w.tracker.calls).containsExactly("byKeys PROJ 1");
        assertThat(events).hasSize(1);
        // nouveau texte : un nouvel événement, le changement garde sa date
        jira("PROJ-5", "wiki:v3", t1.plusSeconds(60));
        watch.tick();
        assertThat(events).hasSize(2);
        assertThat(watch.view(story.id()).changedAt()).isEqualTo(v.changedAt());
    }

    @Test
    void statutSeulOuRetourALaReferencePasDAlerte() {
        jira("PROJ-5", "wiki:v1", JiraWorld.JIRA_T0.plusSeconds(600));
        watch.tick();
        assertThat(watch.view(story.id()).pending()).isFalse();
        jira("PROJ-5", "wiki:v2", JiraWorld.JIRA_T0.plusSeconds(700));
        watch.tick();
        jira("PROJ-5", "wiki:v1", JiraWorld.JIRA_T0.plusSeconds(800));
        watch.tick();
        assertThat(watch.view(story.id()).pending()).isFalse();
        assertThat(events).hasSize(1);
    }

    @Test
    void lienSansReferenceInitialiseOuSignale() {
        Session quiet = other("PROJ-11", Duration.ZERO);
        jira("PROJ-11", "wiki:x", JiraWorld.JIRA_T0);
        watch.check(quiet.id());
        assertThat(watch.view(quiet.id()).pending()).isFalse();
        assertThat(w.watches.find(quiet.id()).orElseThrow().referenceKnown()).isTrue();

        Session moved = other("PROJ-12", Duration.ZERO);
        jira("PROJ-12", "wiki:changé", JiraWorld.JIRA_T0.plusSeconds(60));
        watch.check(moved.id());
        WatchTickets.View v = watch.view(moved.id());
        assertThat(v.pending()).isTrue();
        assertThat(v.referenceKnown()).isFalse();
        assertThat(v.diff()).isNull();
        assertThat(v.jiraText()).endsWith("changé");
    }

    @Test
    void jiraInjoignableRienNeChange() {
        jira("PROJ-5", "wiki:v2", JiraWorld.JIRA_T0.plusSeconds(600));
        w.tracker.failure = IssueTrackerException.Kind.UNREACHABLE;
        assertThat(watch.tick()).isZero();
        assertThat(watch.view(story.id()).pending()).isFalse();
        assertThatThrownBy(() -> watch.check(story.id())).isInstanceOfSatisfying(DomainException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.JIRA_UNREACHABLE));
        assertThat(events).isEmpty();
    }

    @Test
    void lesLecturesAnciennesDesAgentsSontPurgees() {
        w.featureReads.save(new AgentFeatureRead("1-1", "PROJ-5", "# x", w.clock.now().minus(Duration.ofDays(8))));
        watch.tick();
        assertThat(w.featureReads.rows).isEmpty();
    }

    @Test
    void storyNonLieeIntrouvable() {
        Session alone = w.generatedSession();
        assertThatThrownBy(() -> watch.view(alone.id())).isInstanceOfSatisfying(DomainException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
    }

    @Test
    void integrerAvanceLaReferenceEtMarqueLesModificationsAEnvoyer() {
        jira("PROJ-5", "wiki:v2", JiraWorld.JIRA_T0.plusSeconds(600));
        watch.tick();
        WatchTickets.View v = watch.integrate(story.id());
        assertThat(v.pending()).isFalse();
        TicketWatch t = w.watches.find(story.id()).orElseThrow();
        assertThat(t.referenceText()).endsWith("v2");
        LinkedJiraTicket link = w.tickets.findBySession(story.id()).orElseThrow();
        assertThat(link.syncState()).isEqualTo(LinkedJiraTicket.SyncState.LOCAL_AHEAD);
        assertThat(link.lastKnownUpdated()).isEqualTo(JiraWorld.JIRA_T0.plusSeconds(600));
        assertThat(w.tracker.writes).isEmpty();
        assertThatThrownBy(() -> watch.integrate(story.id())).isInstanceOfSatisfying(DomainException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.NO_TICKET_CHANGE));
    }
}
