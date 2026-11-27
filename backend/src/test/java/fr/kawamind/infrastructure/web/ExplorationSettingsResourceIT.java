package fr.kawamind.infrastructure.web;

import static fr.kawamind.support.LocalApi.api;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.nullValue;

import io.quarkus.test.junit.QuarkusTest;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** T036, T042 (025, contracts/rest-api.md) : modèle d'exploration et qualification locale. */
@QuarkusTest
@org.junit.jupiter.api.parallel.Isolated
class ExplorationSettingsResourceIT {

    @BeforeEach
    void connecte() {
        String flowId = api().post("/api/settings/copilot/device-flow").then().statusCode(200).extract()
                .path("flowId");
        api().get("/api/settings/copilot/device-flow/" + flowId);
        api().get("/api/settings/copilot/device-flow/" + flowId).then().body("state", equalTo("CONNECTED"));
        api().body(Map.of("model", (Object) "")).put("/api/settings/exploration/model").then().statusCode(200);
    }

    @Test
    void lesModelesDisponiblesEtLeurEtatSansReglage() {
        api().get("/api/settings/exploration").then().statusCode(200)
                .body("chosen", nullValue())
                .body("effective", nullValue())
                .body("fallback", equalTo("NOT_SET"))
                .body("models.id", hasItems("model-a", "model-b", "model-c"))
                .body("models.find { it.id == 'model-c' }.verdict", equalTo("NONE"));
    }

    @Test
    void unModeleNonQualifieOuIndisponibleEstRefuse() {
        api().body(Map.of("model", "model-c")).put("/api/settings/exploration/model").then().statusCode(422)
                .body("code", equalTo("MODEL_NOT_QUALIFIED"));
        api().body(Map.of("model", "inexistant")).put("/api/settings/exploration/model").then().statusCode(422)
                .body("code", equalTo("MODEL_UNAVAILABLE"));
    }

    @Test
    void laQualificationLocaleExigeUneConfirmation() {
        api().body(Map.of("model", "model-c", "confirmed", false)).post("/api/settings/exploration/qualifications")
                .then().statusCode(422).body("code", equalTo("CONFIRMATION_REQUIRED"));
        api().body(Map.of("model", "inexistant", "confirmed", true)).post("/api/settings/exploration/qualifications")
                .then().statusCode(422).body("code", equalTo("MODEL_UNAVAILABLE"));
    }

    @Test
    void lesEcrituresSansOrigineSontRefusees() {
        io.restassured.RestAssured.given().contentType("application/json").body(Map.of("model", "model-c"))
                .put("/api/settings/exploration/model").then().statusCode(403);
    }
}
