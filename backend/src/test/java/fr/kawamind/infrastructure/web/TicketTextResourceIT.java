package fr.kawamind.infrastructure.web;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.put;
import static com.github.tomakehurst.wiremock.client.WireMock.putRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static fr.kawamind.support.LocalApi.api;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;

import com.github.tomakehurst.wiremock.WireMockServer;
import io.quarkus.test.junit.QuarkusTest;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** T010 (037, contracts/rest-api.md) : texte du ticket d'une story pas encore rédigée. */
@QuarkusTest
@org.junit.jupiter.api.parallel.Isolated
class TicketTextResourceIT {

    static WireMockServer jira;
    String key;

    @jakarta.inject.Inject
    fr.kawamind.application.specification.TicketTextProposals proposals;

    static final String DESCRIPTION = "h2. Besoin\\nLes clients doivent pouvoir payer leur panier en ligne par carte "
            + "bancaire. IT-IMPORT";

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
        key = "RET-" + ThreadLocalRandom.current().nextInt(1, 1_000_000);
        api().body(Map.of("serverUrl", "http://127.0.0.1:" + jira.port(), "defaultProjectKey", "RET",
                "acceptInsecureHttp", true, "token", "TEST-JIRA-PAT")).put("/api/settings/jira").then().statusCode(200);
        api().body(Map.of("granted", true)).put("/api/consents/JIRA").then().statusCode(204);
        api().body(Map.of("granted", true)).put("/api/consents/COPILOT").then().statusCode(204);
    }

    String importAsIs() {
        jira.stubFor(get(urlPathEqualTo("/rest/api/2/issue/" + key)).willReturn(okJson("""
                {"key":"%s","fields":{"summary":"Paiement en ligne","description":"%s","updated":"%s"}}"""
                .formatted(key, DESCRIPTION, "2026-12-21T09:00:00.000+0000"))));
        return api().post("/api/jira/issues/" + key + "/import").then().statusCode(201).extract().path("id");
    }

    @Test
    void lireEtRetoucherLeTexte() {
        String id = importAsIs();
        String hash = api().get("/api/sessions/" + id + "/ticket-text").then().statusCode(200)
                .body("text", startsWith("## Besoin"))
                .body("syncState", equalTo("IN_SYNC"))
                .body("editable", equalTo(true))
                .body("edits", hasSize(0))
                .extract().path("hash");

        String edited = "## Besoin\nLes clients doivent pouvoir payer leur panier par carte ou par virement.";
        api().body(Map.of("text", edited, "baseHash", hash)).put("/api/sessions/" + id + "/ticket-text").then()
                .statusCode(200)
                .body("text", equalTo(edited))
                .body("syncState", equalTo("LOCAL_AHEAD"))
                .body("edits", hasSize(1))
                .body("edits[0].origin", equalTo("MANUAL"))
                .body("edits[0].unifiedDiff", org.hamcrest.Matchers.containsString("+Les clients"));
        api().get("/api/sessions/" + id).then().body("ticketText", equalTo(edited)).body("written", equalTo(false));

        // texte périmé, texte vide
        api().body(Map.of("text", edited + " Encore.", "baseHash", hash)).put("/api/sessions/" + id + "/ticket-text")
                .then().statusCode(409).body("code", equalTo("STALE_PROPOSAL"));
        String now = api().get("/api/sessions/" + id + "/ticket-text").then().extract().path("hash");
        api().body(Map.of("text", " ", "baseHash", now)).put("/api/sessions/" + id + "/ticket-text").then()
                .statusCode(422);
    }

    @Test
    void storyRedigeeSansTexteDeTicket() {
        String id = importAsIs();
        api().post("/api/sessions/" + id + "/versions").then().statusCode(201);
        api().get("/api/sessions/" + id + "/ticket-text").then().statusCode(409)
                .body("code", equalTo("TICKET_TEXT_UNAVAILABLE"));
    }

    void stubIssue(String description, String updated) {
        jira.stubFor(get(urlPathEqualTo("/rest/api/2/issue/" + key)).willReturn(okJson("""
                {"key":"%s","fields":{"summary":"Paiement en ligne","description":"%s","updated":"%s"}}"""
                .formatted(key, description, updated))));
    }

    String edit(String id, String text) {
        String hash = api().get("/api/sessions/" + id + "/ticket-text").then().extract().path("hash");
        api().body(Map.of("text", text, "baseHash", hash)).put("/api/sessions/" + id + "/ticket-text").then()
                .statusCode(200);
        return text;
    }

    /** T015 (US2) : envoi du texte retouché, conflit avec le diff Jira. */
    @Test
    void envoyerLeTexteRetoucheDansJira() {
        String id = importAsIs();
        edit(id, "## Besoin\nPaiement par carte ou par virement.");
        jira.stubFor(put(urlPathEqualTo("/rest/api/2/issue/" + key)).willReturn(aResponse().withStatus(204)));
        api().body(Map.of("confirm", true)).post("/api/sessions/" + id + "/ticket-text/push").then().statusCode(200)
                .body("syncState", equalTo("IN_SYNC"))
                .body("text", equalTo("## Besoin\nPaiement par carte ou par virement."));
        jira.verify(1, putRequestedFor(urlPathEqualTo("/rest/api/2/issue/" + key))
                .withRequestBody(equalToJson("""
                        {"fields":{"description":"h2. Besoin\\n\\nPaiement par carte ou par virement.\\n"}}""", true, true)));
    }

    @Test
    void conflitPuisRepriseDeLaVersionJira() {
        String id = importAsIs();
        edit(id, "## Besoin\nPaiement par carte ou par virement.");
        stubIssue("h2. Besoin\\nPaiement en trois fois.", "2026-12-21T11:00:00.000+0000");
        api().body(Map.of("confirm", true)).post("/api/sessions/" + id + "/ticket-text/push").then().statusCode(409)
                .body("code", equalTo("JIRA_CONFLICT"))
                .body("localMarkdown", equalTo("## Besoin\nPaiement par carte ou par virement."))
                .body("jiraDescriptionMarkdown", startsWith("## Besoin"))
                .body("referenceKnown", equalTo(true));
        api().body(Map.of("confirm", true, "conflictResolution", "TAKE_JIRA"))
                .post("/api/sessions/" + id + "/ticket-text/push").then().statusCode(200)
                .body("syncState", equalTo("IN_SYNC"))
                .body("text", org.hamcrest.Matchers.containsString("trois fois"))
                .body("edits[0].origin", equalTo("JIRA"));
        jira.verify(0, putRequestedFor(urlPathEqualTo("/rest/api/2/issue/" + key)));
    }

    /** T026 (US1) : une proposition de l'IA relue, acceptée, périmée ou rejetée. */
    @Test
    void propositionRelueAccepteeOuRejetee() {
        String id = importAsIs();
        java.util.UUID story = java.util.UUID.fromString(id);
        String text = api().get("/api/sessions/" + id + "/ticket-text").then().statusCode(200).extract().path("text");
        String proposed = text + "\n\nLe paiement par virement est aussi possible.";
        var p = proposals.propose(story, text, proposed, "Ajoute le virement.",
                fr.kawamind.application.specification.TicketTextProposals.Origin.DISCUSSION, null, null);

        api().get("/api/sessions/" + id + "/ticket-text/proposals/" + p.id()).then().statusCode(200)
                .body("text", equalTo(proposed))
                .body("summary", equalTo("Ajoute le virement."))
                .body("stale", equalTo(false))
                .body("origin", equalTo("DISCUSSION"))
                .body("unifiedDiff", startsWith("--- Texte actuel"));
        api().post("/api/sessions/" + id + "/ticket-text/proposals/" + p.id() + "/accept").then().statusCode(200)
                .body("text", equalTo(proposed))
                .body("syncState", equalTo("LOCAL_AHEAD"))
                .body("edits[0].origin", equalTo("AI"));
        api().get("/api/sessions/" + id + "/ticket-text/proposals/" + p.id()).then().statusCode(404);

        var stale = proposals.propose(story, text, text + " Autre.", "x",
                fr.kawamind.application.specification.TicketTextProposals.Origin.DISCUSSION, null, null);
        api().get("/api/sessions/" + id + "/ticket-text/proposals/" + stale.id()).then().statusCode(200)
                .body("stale", equalTo(true));
        api().post("/api/sessions/" + id + "/ticket-text/proposals/" + stale.id() + "/accept").then().statusCode(409)
                .body("code", equalTo("STALE_PROPOSAL"));
        api().delete("/api/sessions/" + id + "/ticket-text/proposals/" + stale.id()).then().statusCode(204);
        api().get("/api/sessions/" + id + "/ticket-text/proposals/" + stale.id()).then().statusCode(404);
    }

    /** T037 (US4) : séance de relecture du texte du ticket, passage par passage. */
    @Test
    void seanceSurLeTexteDuTicket() {
        String id = importAsIs();
        String text = "## Contexte\nLes clients paient en ligne.\n\n## Règles\nPaiement par carte uniquement.";
        String hash = api().get("/api/sessions/" + id + "/ticket-text").then().statusCode(200).extract().path("hash");
        api().body(Map.of("text", text, "baseHash", hash)).put("/api/sessions/" + id + "/ticket-text").then()
                .statusCode(200);
        api().get("/api/sessions").then().statusCode(200)
                .body("find { it.id == '" + id + "' }.reviewable", equalTo(true));

        String interview = api().body(Map.of("specs", java.util.List.of(Map.of("sessionId", id,
                        "excluded", java.util.List.of())), "participants", java.util.List.of("Julie M.")))
                .post("/api/interviews").then().statusCode(201)
                .body("specs[0].ticketText", equalTo(text))
                .extract().path("id");
        api().body(Map.of()).post("/api/interviews/" + interview + "/start").then().statusCode(200)
                .body("specs[0].version", equalTo(0))
                .body("stops.kind", org.hamcrest.Matchers.contains("PASSAGE", "PASSAGE"))
                .body("stops[1].label", equalTo("Passage 2 — Règles"))
                .body("stops[1].anchor.element", equalTo("P-02"));
        api().body(Map.of("sessionId", id, "anchor", Map.of("element", "P-02", "alternative", false),
                        "origin", "REMARK", "text", "Ajouter le virement", "outcome", "CHANGE"))
                .post("/api/interviews/" + interview + "/points").then().statusCode(201);
        api().body(Map.of("sessionId", id, "anchor", Map.of("element", "UC-01", "alternative", false),
                        "origin", "REMARK", "text", "x"))
                .post("/api/interviews/" + interview + "/points").then().statusCode(422);
        api().post("/api/interviews/" + interview + "/finish").then().statusCode(200)
                .body("specs[0].revisionAvailable", equalTo(true));
        api().get("/api/interviews/" + interview + "/report").then().statusCode(200)
                .body("text", org.hamcrest.Matchers.containsString("Passage 2 — Règles"));
    }
}
