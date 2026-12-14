package fr.kawamind.infrastructure.web;

import static fr.kawamind.support.LocalApi.api;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.nullValue;

import fr.kawamind.domain.jira.LinkedJiraTicket;
import fr.kawamind.domain.knowledge.KnowledgeItem;
import fr.kawamind.domain.knowledge.KnowledgeKind;
import fr.kawamind.domain.port.KnowledgeIndex;
import fr.kawamind.domain.port.LinkedTicketRepository;
import fr.kawamind.domain.port.ProjectSprints;
import fr.kawamind.domain.sprint.Sprint;
import fr.kawamind.domain.sprint.SprintOutcome;
import fr.kawamind.domain.sprint.SprintSnapshot;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * T014, T022 (031, contracts/rest-api.md) : rubrique « Sprint en cours », filtre sprint de la vue
 * Jira et sprint des stories, lus dans l'état local (Jira configuré sur une adresse injoignable).
 */
@QuarkusTest
@org.junit.jupiter.api.parallel.Isolated
class SprintResourceIT {

    static final String DEFAULT = "00000000-0000-0000-0000-000000000001";
    static final UUID PROJECT = UUID.fromString(DEFAULT);
    static final Instant AT = Instant.parse("2099-01-01T00:00:00Z");
    static final List<String> KEYS = List.of("SPRT-1", "SPRT-2", "SPRT-3");

    @Inject
    KnowledgeIndex index;
    @Inject
    ProjectSprints sprints;
    @Inject
    LinkedTicketRepository tickets;
    @Inject
    EntityManager em;

    String story;

    @BeforeEach
    void etat() {
        QuarkusTransaction.requiringNew().run(() -> {
            index.save(KnowledgeItem.ticket(PROJECT, "SPRT-1", "À importer", "", "À faire", "new", "Story", AT, AT),
                    null, null);
            index.save(KnowledgeItem.ticket(PROJECT, "SPRT-2", "Importée", "", "À faire", "new", "Story", AT, AT),
                    null, null);
            index.save(KnowledgeItem.ticket(PROJECT, "SPRT-3", "Hors sprint", "", "À faire", "new", "Story", AT, AT),
                    null, null);
        });
        api().body(Map.of("serverUrl", "http://127.0.0.1:9", "defaultProjectKey", "SPRT", "acceptInsecureHttp", true,
                "token", "TEST-JIRA-PAT")).put("/api/settings/jira").then().statusCode(200);
        SessionResourceIT.copilotConsent(true);
        story = SessionResourceIT.create("IT-OK").getString("id");
        tickets.save(LinkedJiraTicket.asIs(UUID.fromString(story), "SPRT-2", "http://127.0.0.1:9/browse/SPRT-2",
                "Story", AT, "h", "texte", AT));
    }

    @AfterEach
    void nettoyer() {
        api().delete("/api/sessions/" + story);
        api().delete("/api/settings/jira");
        QuarkusTransaction.requiringNew().run(() -> {
            KEYS.forEach(k -> index.delete(PROJECT, new KnowledgeIndex.Key(KnowledgeKind.TICKET, k, 0)));
            for (String table : List.of("ticket_sprint", "project_sprint", "project_sprint_read")) {
                em.createNativeQuery("delete from " + table + " where project_id = ?1").setParameter(1, DEFAULT)
                        .executeUpdate();
            }
        });
    }

    void sprint48() {
        sprints.replace(PROJECT, new SprintSnapshot(SprintOutcome.AVAILABLE,
                List.of(new Sprint(412, 7, "Sprint 48", null, Instant.parse("2026-12-19T16:00:00Z"))),
                Map.of(412L, Set.of("SPRT-1", "SPRT-2")), Instant.parse("2026-12-14T08:00:00Z")));
    }

    @Test
    void sansLectureLaRubriqueAttendLaSynchronisation() {
        api().get("/api/projects/" + DEFAULT + "/sprint").then().statusCode(200)
                .body("outcome", equalTo("NOT_READ")).body("readAt", nullValue()).body("sprints", empty());
    }

    @Test
    void laRubriqueDonneLesTicketsDuSprintEtLeurAction() {
        sprint48();
        api().get("/api/projects/" + DEFAULT + "/sprint").then().statusCode(200)
                .body("outcome", equalTo("AVAILABLE"))
                .body("readAt", equalTo("2026-12-14T08:00:00Z"))
                .body("sprints.name", contains("Sprint 48"))
                .body("sprints[0].endAt", equalTo("2026-12-19T16:00:00Z"))
                .body("sprints[0].items.key", contains("SPRT-1", "SPRT-2"))
                .body("sprints[0].items[0].rank", equalTo("TO_IMPORT"))
                .body("sprints[0].items[0].nextAction", equalTo("IMPORT"))
                .body("sprints[0].items[0].sessionId", nullValue())
                .body("sprints[0].items[1].sessionId", equalTo(story))
                .body("sprints[0].items[1].rank", equalTo("TO_WRITE"))
                .body("sprints[0].items[1].step", equalTo("QUESTIONING"))
                .body("sprints[0].items[1].nextAction", equalTo("ANSWER"));
    }

    @Test
    void laVueJiraEtLesStoriesPortentLeSprint() {
        sprint48();
        api().queryParam("sprint", true).queryParam("labelled", false)
                .get("/api/projects/" + DEFAULT + "/jira-issues").then().statusCode(200)
                .body("issues.key", containsInAnyOrder("SPRT-1", "SPRT-2"))
                .body("issues[0].sprint.name", equalTo("Sprint 48"))
                .body("issues[0].sprint.id", equalTo(412));
        api().get("/api/sessions").then().statusCode(200)
                .body("find { it.id == '" + story + "' }.sprint.name", equalTo("Sprint 48"));
    }

    @Test
    void projetInconnu() {
        api().get("/api/projects/" + UUID.randomUUID() + "/sprint").then().statusCode(404);
    }
}
