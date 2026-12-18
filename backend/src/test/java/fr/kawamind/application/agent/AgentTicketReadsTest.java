package fr.kawamind.application.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.kawamind.application.jira.TicketReferences;
import fr.kawamind.application.jira.WatchTickets;
import fr.kawamind.domain.consent.ConsentService;
import fr.kawamind.domain.error.TicketChangedException;
import fr.kawamind.domain.jira.IssueTrackerException;
import fr.kawamind.domain.jira.JiraIssue;
import fr.kawamind.domain.session.Session;
import fr.kawamind.support.InMemoryTasks;
import fr.kawamind.support.JiraWorld;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** T022 (035, US3, research R6) : lectures des tickets par connexion d'agent. */
class AgentTicketReadsTest {

    final JiraWorld w = new JiraWorld().configureJira().grant(ConsentService.JIRA);
    AgentTicketReads reads;
    Session story;

    @BeforeEach
    void setUp() {
        TicketReferences references = new TicketReferences(w.watches, w.markup, w.clock);
        WatchTickets watch = new WatchTickets(w.tickets, w.watches, w.sessions, w.versions, new InMemoryTasks(),
                w.featureReads, w.tracker, w.jira, references,
                (before, after, l1, l2) -> "--- " + l1 + "\n+++ " + l2 + "\n-" + before + "\n+" + after, e -> {
                }, w.clock, w.ids);
        reads = new AgentTicketReads(w.featureReads, w.watches, w.tickets, watch,
                (before, after, l1, l2) -> "--- " + l1 + "\n+++ " + l2 + "\n-" + before + "\n+" + after, w.clock);
        story = w.generatedSession();
        w.link(story, "PROJ-5", "wiki:v1");
        references.exchanged(story.id(), w.tracker.issues.get("PROJ-5"), "u");
    }

    void jira(String wiki, int seconds) {
        JiraIssue old = w.tracker.issues.get("PROJ-5");
        w.tracker.issues.put("PROJ-5", new JiraIssue("PROJ-5", old.summary(), wiki, JiraWorld.JIRA_T0.plusSeconds(seconds)));
    }

    @Test
    void laLectureEstComparéeALaPrécédenteDeLaConnexion() {
        assertThat(reads.read("1-1", story.id()).changed()).isFalse();
        assertThat(w.featureReads.find("1-1", "PROJ-5")).get().satisfies(r -> assertThat(r.ticketText()).endsWith("v1"));
        jira("wiki:v2", 600);
        AgentTicketReads.Change peek = reads.peek("1-1", story.id());
        assertThat(peek.changed()).isTrue();
        assertThat(peek.jiraDiff()).contains("--- Lu").contains("+# Réserver une salle\n\nv2");
        // peek n'enregistre rien
        assertThat(w.featureReads.find("1-1", "PROJ-5").orElseThrow().ticketText()).endsWith("v1");
        AgentTicketReads.Change reread = reads.read("1-1", story.id());
        assertThat(reread.changed()).isTrue();
        assertThat(reads.read("1-1", story.id()).changed()).isFalse();
    }

    @Test
    void refusTantQueLaConnexionNaPasRelu() {
        reads.read("1-1", story.id());
        jira("wiki:v2", 600);
        assertThatThrownBy(() -> reads.require("1-1", story.id())).isInstanceOfSatisfying(TicketChangedException.class,
                e -> {
                    assertThat(e.issueKey()).isEqualTo("PROJ-5");
                    assertThat(e.jiraDiff()).contains("+# Réserver une salle\n\nv2");
                });
        // une connexion qui n'a jamais lu n'est pas refusée ; une autre connexion qui avait lu l'est
        assertThat(reads.require("2-2", story.id()).changed()).isFalse();
        reads.read("1-1", story.id());
        assertThat(reads.require("1-1", story.id()).changed()).isFalse();
    }

    @Test
    void premiereLectureMontreLeChangementEnAttente() {
        jira("wiki:v2", 600);
        AgentTicketReads.Change first = reads.read("3-3", story.id());
        assertThat(first.changed()).isTrue();
        assertThat(first.jiraDiff()).contains("--- Référence");
    }

    @Test
    void jiraInjoignableLeDernierTexteConnuSert() {
        reads.read("1-1", story.id());
        jira("wiki:v2", 600);
        w.tracker.failure = IssueTrackerException.Kind.UNREACHABLE;
        assertThat(reads.require("1-1", story.id()).changed()).isFalse();
    }

    @Test
    void ticketNonReprisLuPuisImporteApresChangement() {
        assertThat(reads.read("1-1", "PROJ-9", "# Réserver une salle\n\nancien").changed()).isFalse();
        assertThat(reads.read("1-1", "PROJ-9", "# Réserver une salle\n\nancien").changed()).isFalse();
        // importé implicitement après un changement dans Jira : la lecture de la connexion fait foi
        Session imported = w.generatedSession();
        w.link(imported, "PROJ-9", "wiki:nouveau");
        assertThatThrownBy(() -> reads.require("1-1", imported.id())).isInstanceOf(TicketChangedException.class);
        assertThat(reads.require("1-1", w.generatedSession().id()).changed()).isFalse();
    }
}
