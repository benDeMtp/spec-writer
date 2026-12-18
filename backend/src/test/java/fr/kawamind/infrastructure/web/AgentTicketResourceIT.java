package fr.kawamind.infrastructure.web;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.put;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static com.github.tomakehurst.wiremock.stubbing.Scenario.STARTED;
import static fr.kawamind.support.LocalApi.api;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;

import com.github.tomakehurst.wiremock.WireMockServer;
import fr.kawamind.domain.knowledge.KnowledgeItem;
import fr.kawamind.domain.knowledge.KnowledgeKind;
import fr.kawamind.domain.port.KnowledgeIndex;
import fr.kawamind.domain.port.LinkedTicketRepository;
import fr.kawamind.domain.project.Project;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * T011, T016 (034, contracts/agent-api.md) : un ticket du périmètre que personne n'a repris est listé,
 * lu par sa clé sans rien créer, puis importé tel quel à la première écriture d'un agent.
 */
@QuarkusTest
@org.junit.jupiter.api.parallel.Isolated
class AgentTicketResourceIT {

    static final UUID PROJECT = Project.DEFAULT_ID;
    static final Instant AT = Instant.parse("2099-01-01T00:00:00Z");
    static WireMockServer jira;

    @Inject
    KnowledgeIndex index;
    @Inject
    LinkedTicketRepository tickets;
    @Inject
    EntityManager em;

    String key;

    @BeforeAll
    static void start() {
        jira = new WireMockServer(options().bindAddress("127.0.0.1").dynamicPort());
        jira.start();
    }

    @AfterAll
    static void stop() {
        jira.stop();
    }

    @BeforeEach
    void setUp() {
        jira.resetAll();
        key = "AGT-" + ThreadLocalRandom.current().nextInt(1, 1_000_000);
        api().body(Map.of("serverUrl", "http://127.0.0.1:" + jira.port(), "defaultProjectKey", "AGT", "acceptInsecureHttp",
                true, "token", "TEST-JIRA-PAT")).put("/api/settings/jira").then().statusCode(200);
        SearchAndJiraResourceIT.consent("JIRA", true);
        api().body(Map.of("enabled", true)).put("/api/settings/agent-access").then().statusCode(204);
        QuarkusTransaction.requiringNew().run(() -> index.save(KnowledgeItem.ticket(PROJECT, key, "Relances",
                "Texte coupé de l'index", "À faire", "new", "Story", AT, AT), null, null));
        jira.stubFor(get(urlPathEqualTo("/rest/api/2/issue/" + key)).inScenario("t").whenScenarioStateIs(STARTED)
                .willReturn(okJson(issue("À faire", "new"))));
    }

    String issue(String status, String category) {
        return """
                {"key":"%s","fields":{"summary":"Relances","description":"Le commercial relance automatiquement les devis *expirés* depuis plus de trente jours, par courriel, avec copie au client.",
                 "issuetype":{"name":"Story"},"updated":"2026-12-18T09:00:00.000+0000",
                 "status":{"name":"%s","statusCategory":{"key":"%s"}}}}""".formatted(key, status, category);
    }

    @AfterEach
    void nettoyer() {
        tickets.findByIssueKey(key).ifPresent(l -> api().delete("/api/sessions/" + l.sessionId()));
        QuarkusTransaction.requiringNew()
                .run(() -> index.delete(PROJECT, new KnowledgeIndex.Key(KnowledgeKind.TICKET, key, 0)));
        api().body(Map.of("enabled", false)).put("/api/settings/agent-access").then().statusCode(204);
        api().delete("/api/settings/jira");
    }

    long imports() {
        return QuarkusTransaction.requiringNew().call(() -> ((Number) em.createNativeQuery(
                "select count(*) from agent_access_log where operation = 'IMPORT_TICKET' and task_key = ?1")
                .setParameter(1, key).getSingleResult()).longValue());
    }

    @Test
    void unTicketNonReprisEstListeEtLuParSaCleSansRienCreer() throws Exception {
        String secret = AgentResourceIT.secret();
        AgentResourceIT.agent(secret).get("/api/agent/projects/" + PROJECT + "/features").then().statusCode(200)
                .body("find { it.id == '" + key + "' }.source", equalTo("TICKET"))
                .body("find { it.id == '" + key + "' }.status", equalTo("READY"))
                .body("find { it.id == '" + key + "' }.trackerStatus", equalTo("À faire"))
                .body("find { it.id == '" + key + "' }.written", equalTo(false));

        AgentResourceIT.agent(secret).get("/api/agent/features/" + key).then().statusCode(200)
                .body("id", equalTo(key))
                .body("source", equalTo("TICKET"))
                .body("written", equalTo(false))
                .body("markdown", containsString("# Relances"))
                .body("markdown", containsString("expirés"));
        assertThat(tickets.findByIssueKey(key)).isEmpty();
        assertThat(imports()).isZero();

        AgentResourceIT.agent(secret).get("/api/agent/features/AGT-0").then().statusCode(404)
                .body("code", equalTo("NOT_FOUND"));
    }

    @Test
    void laPremiereEcritureImporteLeTicketUneSeuleFois() throws Exception {
        jira.stubFor(get(urlPathEqualTo("/rest/api/2/issue/" + key + "/transitions")).willReturn(okJson("""
                {"transitions":[{"id":"21","name":"Commencer","to":{"name":"En cours","statusCategory":{"key":"indeterminate"}}}]}""")));
        jira.stubFor(get(urlPathEqualTo("/rest/api/2/myself")).willReturn(okJson("{\"name\":\"ada\"}")));
        jira.stubFor(put(urlPathEqualTo("/rest/api/2/issue/" + key + "/assignee")).willReturn(aResponse().withStatus(204)));
        jira.stubFor(post(urlPathEqualTo("/rest/api/2/issue/" + key + "/transitions")).inScenario("t")
                .willSetStateTo("en cours").willReturn(aResponse().withStatus(204)));
        jira.stubFor(get(urlPathEqualTo("/rest/api/2/issue/" + key)).inScenario("t").whenScenarioStateIs("en cours")
                .willReturn(okJson(issue("En cours", "indeterminate"))));
        String secret = AgentResourceIT.secret();

        AgentResourceIT.agent(secret).body(Map.of("status", "IN_PROGRESS")).put("/api/agent/features/" + key + "/status")
                .then().log().ifValidationFails().statusCode(200).body("status", equalTo("IN_PROGRESS"));
        UUID story = tickets.findByIssueKey(key).orElseThrow().sessionId();
        assertThat(imports()).isEqualTo(1);
        jira.verify(1, postRequestedFor(urlPathEqualTo("/rest/api/2/issue/" + key + "/transitions")));

        // la clé désigne désormais la story : aucune seconde story, aucun second import
        AgentResourceIT.agent(secret).body(Map.of("status", "IN_PROGRESS")).put("/api/agent/features/" + key + "/status")
                .then().statusCode(200);
        assertThat(tickets.findByIssueKey(key).orElseThrow().sessionId()).isEqualTo(story);
        assertThat(imports()).isEqualTo(1);
        AgentResourceIT.agent(secret).get("/api/agent/projects/" + PROJECT + "/features").then().statusCode(200)
                .body("findAll { it.key == '" + key + "' }.source", equalTo(java.util.List.of("STORY")))
                .body("id", hasItem(story.toString()));
    }

    /** T024 (035, US3, quickstart 5) : la connexion qui a lu le ticket doit le relire après un changement. */
    @Test
    void unTicketModifieApresLectureEstRefuseJusquALaRelecture() throws Exception {
        String secret = AgentResourceIT.secret();
        AgentResourceIT.agent(secret).header("X-Agent-Connection", "it-A").get("/api/agent/features/" + key).then()
                .statusCode(200).body("ticketChanged", equalTo(false));
        jira.stubFor(get(urlPathEqualTo("/rest/api/2/issue/" + key)).willReturn(okJson(issue("À faire", "new")
                .replace("avec copie au client.", "avec copie au directeur commercial.")
                .replace("2026-12-18T09:00:00.000+0000", "2026-12-18T09:30:00.000+0000"))));

        AgentResourceIT.agent(secret).header("X-Agent-Connection", "it-A")
                .get("/api/agent/features/" + key + "/tasks/next").then().statusCode(200)
                .body("ticketChanged", equalTo(true))
                .body("jiraDiff", containsString("+Le commercial relance"));
        AgentResourceIT.agent(secret).header("X-Agent-Connection", "it-A")
                .post("/api/agent/features/" + key + "/tasks/" + key + "-1/start").then().statusCode(409)
                .body("code", equalTo("TICKET_CHANGED"))
                .body("issueKey", equalTo(key))
                .body("jiraDiff", containsString("directeur commercial"));
        // une connexion qui ne l'a jamais lu n'est pas refusée pour ce motif
        AgentResourceIT.agent(secret).header("X-Agent-Connection", "it-B")
                .post("/api/agent/features/" + key + "/tasks/" + key + "-1/start").then()
                .body("code", org.hamcrest.Matchers.not(equalTo("TICKET_CHANGED")));

        AgentResourceIT.agent(secret).header("X-Agent-Connection", "it-A").get("/api/agent/features/" + key).then()
                .statusCode(200).body("ticketChanged", equalTo(true))
                .body("markdown", org.hamcrest.Matchers.notNullValue());
        AgentResourceIT.agent(secret).header("X-Agent-Connection", "it-A")
                .post("/api/agent/features/" + key + "/tasks/" + key + "-1/start").then()
                .body("code", org.hamcrest.Matchers.not(equalTo("TICKET_CHANGED")));
    }
}
