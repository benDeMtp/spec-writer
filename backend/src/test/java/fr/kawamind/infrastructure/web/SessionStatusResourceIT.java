package fr.kawamind.infrastructure.web;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static fr.kawamind.support.LocalApi.api;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.http.Fault;
import io.quarkus.test.junit.QuarkusTest;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** T016 (033) : statut d'une story liée relu dans Jira, vue {@code implementation.tracker}. */
@QuarkusTest
@org.junit.jupiter.api.parallel.Isolated
class SessionStatusResourceIT {

    static WireMockServer jira;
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
        key = "STA-" + ThreadLocalRandom.current().nextInt(1, 1_000_000);
        api().body(Map.of("serverUrl", "http://127.0.0.1:" + jira.port(), "defaultProjectKey", "STA", "acceptInsecureHttp",
                true, "token", "TEST-JIRA-PAT")).put("/api/settings/jira").then().statusCode(200);
        SearchAndJiraResourceIT.consent("JIRA", true);
    }

    void ticket(String status, String category) {
        jira.stubFor(get(urlPathEqualTo("/rest/api/2/issue/" + key)).willReturn(okJson("""
                {"key":"%s","fields":{"summary":"Relances","description":"Le commercial relance automatiquement les devis expirés depuis plus de trente jours, par courriel, avec copie au client.",
                 "updated":"2026-12-18T09:00:00.000+0000",
                 "status":{"name":"%s","statusCategory":{"key":"%s"}}}}""".formatted(key, status, category))));
    }

    @Test
    void leStatutDeLaStorySuitSonTicket() {
        ticket("En revue", "indeterminate");
        String id = api().post("/api/jira/issues/" + key + "/import").then().log().ifValidationFails().statusCode(201).extract().path("id");
        api().get("/api/sessions/" + id).then().statusCode(200)
                .body("implementation.status", equalTo("IN_PROGRESS"))
                .body("implementation.tracker.issueKey", equalTo(key))
                .body("implementation.tracker.status", equalTo("En revue"))
                .body("implementation.tracker.category", equalTo("indeterminate"))
                .body("implementation.tracker.readAt", notNullValue())
                .body("implementation.trackerLinked", equalTo(true))
                .body("implementation.linked", equalTo(true));

        ticket("Terminé", "done");
        api().post("/api/sessions/" + id + "/status/refresh").then().statusCode(200)
                .body("status", equalTo("IMPLEMENTED"))
                .body("tracker.status", equalTo("Terminé"))
                .body("tracker.stale", equalTo(false));

        // Jira injoignable : le dernier statut connu est gardé, signalé comme ancien
        jira.stubFor(get(urlPathEqualTo("/rest/api/2/issue/" + key))
                .willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));
        api().post("/api/sessions/" + id + "/status/refresh").then().statusCode(200)
                .body("status", equalTo("IMPLEMENTED"))
                .body("tracker.status", equalTo("Terminé"))
                .body("tracker.stale", equalTo(true));
    }

    @Test
    void storyNonLieeSansStatutJira() {
        SessionResourceIT.copilotConsent(true);
        String id = SessionResourceIT.create("IT-OK statutnonlie").getString("id");
        api().post("/api/sessions/" + id + "/status/refresh").then().statusCode(200)
                .body("status", equalTo("DRAFT"))
                .body("tracker", nullValue())
                .body("trackerLinked", equalTo(true))
                .body("linked", equalTo(false));
        // T034 : story non liée d'un projet relié, seul le brouillon se choisit
        api().body(Map.of("status", "READY")).put("/api/sessions/" + id + "/status").then().statusCode(409)
                .body("code", equalTo("TICKET_REQUIRED"));
    }

    /** T027 : changer le statut d'une story liée fait la transition dans Jira ; un refus ne change rien. */
    @Test
    void transitionDansJiraEtRefus() {
        ticket("À faire", "new");
        String id = api().post("/api/jira/issues/" + key + "/import").then().statusCode(201).extract().path("id");
        api().body(Map.of("status", "DRAFT")).put("/api/sessions/" + id + "/status").then().statusCode(409)
                .body("code", equalTo("TRANSITION_NOT_ALLOWED"));

        jira.stubFor(get(urlPathEqualTo("/rest/api/2/issue/" + key + "/transitions"))
                .willReturn(okJson("{\"transitions\":[]}")));
        api().body(Map.of("status", "IN_PROGRESS")).put("/api/sessions/" + id + "/status").then().statusCode(409)
                .body("code", equalTo("NO_TRANSITION"))
                .body("userMessage", org.hamcrest.Matchers.containsString("À faire"));

        jira.stubFor(get(urlPathEqualTo("/rest/api/2/issue/" + key + "/transitions")).willReturn(okJson("""
                {"transitions":[{"id":"21","name":"Commencer","to":{"name":"En cours","statusCategory":{"key":"indeterminate"}}}]}""")));
        jira.stubFor(get(urlPathEqualTo("/rest/api/2/myself")).willReturn(okJson("{\"name\":\"ada\"}")));
        jira.stubFor(com.github.tomakehurst.wiremock.client.WireMock.put(urlPathEqualTo("/rest/api/2/issue/" + key + "/assignee"))
                .willReturn(aResponse().withStatus(204)));
        jira.stubFor(com.github.tomakehurst.wiremock.client.WireMock.post(urlPathEqualTo("/rest/api/2/issue/" + key + "/transitions"))
                .willReturn(aResponse().withStatus(400).withHeader("Content-Type", "application/json")
                        .withBody("{\"errorMessages\":[\"Champ Résolution obligatoire\"],\"errors\":{}}")));
        api().body(Map.of("status", "IN_PROGRESS")).put("/api/sessions/" + id + "/status").then().statusCode(409)
                .body("code", equalTo("JIRA_REFUSED"));
        api().get("/api/sessions/" + id).then().body("implementation.status", equalTo("READY"));

        jira.stubFor(com.github.tomakehurst.wiremock.client.WireMock.post(urlPathEqualTo("/rest/api/2/issue/" + key + "/transitions"))
                .willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));
        api().body(Map.of("status", "IN_PROGRESS")).put("/api/sessions/" + id + "/status").then().statusCode(503)
                .body("code", equalTo("JIRA_UNREACHABLE"));

        jira.stubFor(com.github.tomakehurst.wiremock.client.WireMock.post(urlPathEqualTo("/rest/api/2/issue/" + key + "/transitions"))
                .willReturn(aResponse().withStatus(204)));
        // le ticket relu après la transition
        jira.stubFor(get(urlPathEqualTo("/rest/api/2/issue/" + key)).inScenario("transition")
                .whenScenarioStateIs(com.github.tomakehurst.wiremock.stubbing.Scenario.STARTED)
                .willReturn(okJson(issue("À faire", "new"))).willSetStateTo("relu"));
        jira.stubFor(get(urlPathEqualTo("/rest/api/2/issue/" + key)).inScenario("transition").whenScenarioStateIs("relu")
                .willReturn(okJson(issue("En cours", "indeterminate"))));
        api().body(Map.of("status", "IN_PROGRESS")).put("/api/sessions/" + id + "/status").then().statusCode(200)
                .body("status", equalTo("IN_PROGRESS"))
                .body("tracker.status", equalTo("En cours"));
    }

    String issue(String status, String category) {
        return """
                {"key":"%s","fields":{"summary":"Relances","description":"Le commercial relance.",
                 "updated":"2026-12-18T09:00:00.000+0000",
                 "status":{"name":"%s","statusCategory":{"key":"%s"}}}}""".formatted(key, status, category);
    }
}
