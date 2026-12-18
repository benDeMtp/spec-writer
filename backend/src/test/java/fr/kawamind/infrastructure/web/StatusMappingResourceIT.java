package fr.kawamind.infrastructure.web;

import static fr.kawamind.support.LocalApi.api;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;

import io.quarkus.test.junit.QuarkusTest;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** T031 (033, contracts/api.md) : {@code /api/projects/{id}/status-mapping}. */
@QuarkusTest
@org.junit.jupiter.api.parallel.Isolated
class StatusMappingResourceIT {

    String projectId;

    @BeforeEach
    void setUp() {
        projectId = api().body(Map.of("name", "Statuts " + UUID.randomUUID())).post("/api/projects").then()
                .statusCode(201).extract().path("id");
    }

    @AfterEach
    void deleteProject() {
        api().delete("/api/projects/" + projectId + "/indexations/current").then().statusCode(204);
        api().delete("/api/projects/" + projectId + "?sessions=DELETE").then().statusCode(204);
    }

    String path() {
        return "/api/projects/" + projectId + "/status-mapping";
    }

    @Test
    void lireEnregistrerRetirer() {
        api().get(path()).then().statusCode(200).body("configured", equalTo(false)).body("implemented.size()",
                equalTo(0));
        api().body(Map.of("ready", List.of("À faire"), "inProgress", List.of("En cours"), "implemented",
                List.of("En recette", "Terminé"))).put(path()).then().statusCode(200)
                .body("configured", equalTo(true)).body("implemented", contains("En recette", "Terminé"))
                .body("known.name", contains("À faire", "En cours", "En recette", "Terminé"))
                .body("known[0].seen", equalTo(false));
        api().get(path()).then().statusCode(200).body("ready", contains("À faire"));
        api().delete(path()).then().statusCode(204);
        api().get(path()).then().statusCode(200).body("configured", equalTo(false));
    }

    @Test
    void refus() {
        api().body(Map.of("ready", List.of("En cours"), "inProgress", List.of("En cours"))).put(path()).then()
                .statusCode(422).body("code", equalTo("VALIDATION_FAILED"))
                .body("userMessage", containsString("« En cours » est associé deux fois"));
        api().body(Map.of("implemented", List.of("x".repeat(101)))).put(path()).then().statusCode(422);
        api().get("/api/projects/" + UUID.randomUUID() + "/status-mapping").then().statusCode(404)
                .body("code", equalTo("PROJECT_NOT_FOUND"));
    }
}
