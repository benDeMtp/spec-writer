package fr.kawamind.infrastructure.web;

import static fr.kawamind.support.LocalApi.api;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;

import io.quarkus.test.junit.QuarkusTest;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** 030 (contracts/rest-api.md) : {@code /api/projects/{id}/technical-issue-types}. */
@QuarkusTest
@org.junit.jupiter.api.parallel.Isolated
class TechnicalIssueTypesResourceIT {

    String projectId;

    @BeforeEach
    void setUp() {
        projectId = api().body(Map.of("name", "Techniques " + UUID.randomUUID())).post("/api/projects").then()
                .statusCode(201).extract().path("id");
    }

    @AfterEach
    void deleteProject() {
        api().delete("/api/projects/" + projectId + "/indexations/current").then().statusCode(204);
        api().delete("/api/projects/" + projectId + "?sessions=DELETE").then().statusCode(204);
    }

    String path() {
        return "/api/projects/" + projectId + "/technical-issue-types";
    }

    @Test
    void lireEtEnregistrerSansDoublon() {
        api().get(path()).then().statusCode(200).body("issueTypes.size()", equalTo(0));
        api().body(Map.of("issueTypes", List.of("Spike", "spike", "Tâche technique"))).put(path()).then().statusCode(200)
                .body("issueTypes", contains("Spike", "Tâche technique"));
        api().get(path()).then().statusCode(200).body("issueTypes", contains("Spike", "Tâche technique"));
    }

    @Test
    void refus() {
        api().body(Map.of("issueTypes", List.of(" "))).put(path()).then().statusCode(422)
                .body("code", equalTo("VALIDATION_FAILED"));
        api().body(Map.of()).put(path()).then().statusCode(422);
        api().get("/api/projects/" + UUID.randomUUID() + "/technical-issue-types").then().statusCode(404);
    }
}
