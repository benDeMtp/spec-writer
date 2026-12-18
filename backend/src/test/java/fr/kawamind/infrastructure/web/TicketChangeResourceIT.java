package fr.kawamind.infrastructure.web;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static fr.kawamind.support.LocalApi.api;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;

import com.github.tomakehurst.wiremock.WireMockServer;
import io.quarkus.test.junit.QuarkusTest;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** T011, T020 (035, contracts/rest-api.md) : ticket lié relu à la demande, changement montré puis intégré. */
@QuarkusTest
@org.junit.jupiter.api.parallel.Isolated
class TicketChangeResourceIT {

    static WireMockServer jira;
    String key;
    String id;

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
        key = "WAT-" + ThreadLocalRandom.current().nextInt(1, 1_000_000);
        api().body(Map.of("serverUrl", "http://127.0.0.1:" + jira.port(), "defaultProjectKey", "WAT", "acceptInsecureHttp",
                true, "token", "TEST-JIRA-PAT")).put("/api/settings/jira").then().statusCode(200);
        SearchAndJiraResourceIT.consent("JIRA", true);
    }

    @AfterEach
    void nettoyer() {
        if (id != null) {
            api().delete("/api/sessions/" + id);
        }
        api().delete("/api/settings/jira");
    }

    void ticket(String description, String status, String updated) {
        jira.stubFor(get(urlPathEqualTo("/rest/api/2/issue/" + key)).willReturn(okJson("""
                {"key":"%s","fields":{"summary":"Relances","description":"%s",
                 "updated":"%s","status":{"name":"%s","statusCategory":{"key":"new"}}}}"""
                .formatted(key, description, updated, status))));
    }

    static final String TEXT = "Le commercial relance automatiquement les devis expirés depuis plus de trente jours.";

    @Test
    void unChangementDuTexteEstMontreParSonDiffPuisIntegre() {
        ticket(TEXT, "À faire", "2026-12-18T09:00:00.000+0000");
        id = api().post("/api/jira/issues/" + key + "/import").then().statusCode(201).extract().path("id");
        api().get("/api/sessions/" + id + "/ticket-change").then().statusCode(200)
                .body("issueKey", equalTo(key)).body("pending", equalTo(false)).body("referenceKnown", equalTo(true));

        // statut seul : pas de changement
        ticket(TEXT, "En revue", "2026-12-18T09:05:00.000+0000");
        api().post("/api/sessions/" + id + "/ticket-change/check").then().statusCode(200)
                .body("pending", equalTo(false));

        ticket(TEXT + "\\n\\nAjout : copie au directeur commercial.", "En revue", "2026-12-18T09:10:00.000+0000");
        api().post("/api/sessions/" + id + "/ticket-change/check").then().statusCode(200)
                .body("pending", equalTo(true))
                .body("changedAt", notNullValue())
                .body("diff", containsString("+Ajout : copie au directeur commercial."))
                .body("jiraText", containsString("directeur"));
        api().get("/api/sessions/" + id + "/ticket-change").then().statusCode(200).body("pending", equalTo(true));
        api().get("/api/sessions/" + id).then().statusCode(200).body("ticketChanged", equalTo(true));

        api().post("/api/sessions/" + id + "/ticket-change/integrate").then().statusCode(200)
                .body("pending", equalTo(false)).body("diff", nullValue());
        api().post("/api/sessions/" + id + "/ticket-change/integrate").then().statusCode(409)
                .body("code", equalTo("NO_TICKET_CHANGE"));
    }

    @Test
    void storyNonLieeIntrouvableEtRepriseSousConsentement() {
        SessionResourceIT.copilotConsent(true);
        String alone = SessionResourceIT.create("IT-OK surveillance").getString("id");
        try {
            api().get("/api/sessions/" + alone + "/ticket-change").then().statusCode(404).body("code", equalTo("NOT_FOUND"));
            api().post("/api/sessions/" + alone + "/ticket-change/check").then().statusCode(404);
        } finally {
            api().delete("/api/sessions/" + alone);
        }
        ticket(TEXT, "À faire", "2026-12-18T09:00:00.000+0000");
        id = api().post("/api/jira/issues/" + key + "/import").then().statusCode(201).extract().path("id");
        SessionResourceIT.copilotConsent(false);
        api().post("/api/sessions/" + id + "/ticket-change/take").then().statusCode(428)
                .body("code", equalTo("CONSENT_REQUIRED"));
    }
}
