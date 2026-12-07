package fr.kawamind.infrastructure.web;

import static fr.kawamind.support.LocalApi.api;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.nullValue;

import io.quarkus.test.junit.QuarkusTest;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * 029 (contracts/rest-api.md) : vue de la feature d'une story, écart et retour à l'automatique. La
 * résolution par Jira et Confluence est couverte par ResolveStoryFeatureTest, JiraEpicIT et l'E2E us29.
 */
@QuarkusTest
@org.junit.jupiter.api.parallel.Isolated
class StoryFeatureResourceIT {

    @BeforeEach
    void consent() {
        SessionResourceIT.copilotConsent(true);
    }

    @Test
    void uneStorySansTicketNAPasDeFeatureEtPeutEtreEcartee() {
        String id = ExportResourceIT.generated();
        api().get("/api/sessions/" + id + "/feature").then().statusCode(200)
                .body("mode", equalTo("AUTO"))
                .body("state", equalTo("NONE"))
                .body("reason", equalTo("NO_TICKET"))
                .body("page", nullValue())
                .body("level", equalTo("REFERENCE"))
                .body("refreshing", equalTo(false));
        api().body(Map.of("mode", "EXCLUDED")).put("/api/sessions/" + id + "/feature").then().statusCode(200)
                .body("mode", equalTo("EXCLUDED")).body("state", equalTo("EXCLUDED"));
        api().get("/api/sessions/" + id + "/feature").then().body("state", equalTo("EXCLUDED"));
        api().body(Map.of("mode", "AUTO")).put("/api/sessions/" + id + "/feature").then().statusCode(200)
                .body("mode", equalTo("AUTO")).body("reason", equalTo("NO_TICKET"));
    }

    @Test
    void lesDemandesInvalidesSontRefusees() {
        String id = ExportResourceIT.generated();
        api().body(Map.of("mode", "AUTRE")).put("/api/sessions/" + id + "/feature").then().statusCode(422);
        api().body(Map.of("mode", "EXCLUDED", "pageId", "42")).put("/api/sessions/" + id + "/feature").then()
                .statusCode(422);
        api().body(Map.of("mode", "CHOSEN", "pageId", "42", "address", "https://wiki/x")).put("/api/sessions/" + id
                + "/feature").then().statusCode(422).body("userMessage", containsString("adresse"));
        api().get("/api/sessions/" + UUID.randomUUID() + "/feature").then().statusCode(404);
    }
}
