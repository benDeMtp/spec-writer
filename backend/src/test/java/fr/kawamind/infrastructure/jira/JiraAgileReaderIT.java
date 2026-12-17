package fr.kawamind.infrastructure.jira;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.github.tomakehurst.wiremock.WireMockServer;
import fr.kawamind.domain.jira.IssueTrackerException;
import fr.kawamind.domain.jira.JiraEndpoint;
import fr.kawamind.domain.sprint.Sprint;
import fr.kawamind.domain.sprint.SprintOutcome;
import fr.kawamind.domain.sprint.SprintSnapshot;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import java.time.Instant;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** T004 (031, research R1, R3) : sprints actifs d'un projet par l'API Agile de Jira Software. */
@QuarkusTest
@org.junit.jupiter.api.parallel.Isolated
class JiraAgileReaderIT {

    static WireMockServer jira;

    @Inject
    JiraRestClient client;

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
    void reset() {
        jira.resetAll();
    }

    static JiraEndpoint endpoint() {
        return new JiraEndpoint("http://127.0.0.1:" + jira.port(), "TEST-JIRA-PAT", null);
    }

    static void boards(String startAt, String body) {
        jira.stubFor(get(urlPathEqualTo("/rest/agile/1.0/board")).withQueryParam("projectKeyOrId", equalTo("SPR"))
                .withQueryParam("type", equalTo("scrum")).withQueryParam("startAt", equalTo(startAt))
                .willReturn(okJson(body)));
    }

    @Test
    void lesSprintsActifsEtLeursTicketsSontLusPageParPage() {
        boards("0", """
                {"startAt":0,"maxResults":1,"total":2,"isLast":false,"values":[{"id":7,"name":"SPR board","type":"scrum"}]}""");
        boards("1", """
                {"startAt":1,"maxResults":1,"total":2,"isLast":true,"values":[{"id":8,"name":"Autre","type":"scrum"}]}""");
        jira.stubFor(get(urlPathEqualTo("/rest/agile/1.0/board/7/sprint")).withQueryParam("state", equalTo("active"))
                .willReturn(okJson("""
                        {"startAt":0,"maxResults":50,"isLast":true,"values":[{"id":412,"state":"active",
                         "name":"Sprint 48","startDate":"2026-12-08T09:00:00.000+01:00",
                         "endDate":"2026-12-19T17:00:00.000+01:00","originBoardId":7}]}""")));
        jira.stubFor(get(urlPathEqualTo("/rest/agile/1.0/board/8/sprint")).withQueryParam("state", equalTo("active"))
                .willReturn(okJson("""
                        {"startAt":0,"maxResults":50,"isLast":true,"values":[]}""")));
        jira.stubFor(get(urlPathEqualTo("/rest/agile/1.0/board/7/sprint/412/issue"))
                .withQueryParam("jql", equalTo("project = SPR")).withQueryParam("fields", equalTo("key"))
                .withQueryParam("startAt", equalTo("0")).willReturn(okJson("""
                        {"startAt":0,"maxResults":2,"total":3,"issues":[{"key":"SPR-1"},{"key":"SPR-2"}]}""")));
        jira.stubFor(get(urlPathEqualTo("/rest/agile/1.0/board/7/sprint/412/issue"))
                .withQueryParam("startAt", equalTo("2")).willReturn(okJson("""
                        {"startAt":2,"maxResults":2,"total":3,"issues":[{"key":"SPR-3"}]}""")));

        SprintSnapshot read = client.read(endpoint(), "SPR");

        assertThat(read.outcome()).isEqualTo(SprintOutcome.AVAILABLE);
        assertThat(read.sprints()).containsExactly(new Sprint(412, 7, "Sprint 48",
                Instant.parse("2026-12-08T08:00:00Z"), Instant.parse("2026-12-19T16:00:00Z")));
        assertThat(read.members().get(412L)).containsExactlyInAnyOrder("SPR-1", "SPR-2", "SPR-3");
        jira.verify(getRequestedFor(urlPathEqualTo("/rest/agile/1.0/board/7/sprint"))
                .withHeader("Authorization", equalTo("Bearer TEST-JIRA-PAT")));
    }

    @Test
    void sansJiraSoftwareLesSprintsNeSontPasGeres() {
        jira.stubFor(get(urlPathEqualTo("/rest/agile/1.0/board")).willReturn(aResponse().withStatus(404)));
        assertThat(client.read(endpoint(), "SPR").outcome()).isEqualTo(SprintOutcome.NO_AGILE);
    }

    @Test
    void sansTableauOuSansAccesLeProjetNAPasDeSprint() {
        boards("0", """
                {"startAt":0,"maxResults":50,"total":0,"isLast":true,"values":[]}""");
        assertThat(client.read(endpoint(), "SPR").outcome()).isEqualTo(SprintOutcome.NO_BOARD);

        jira.resetAll();
        jira.stubFor(get(urlPathEqualTo("/rest/agile/1.0/board")).willReturn(aResponse().withStatus(403)));
        assertThat(client.read(endpoint(), "SPR").outcome()).isEqualTo(SprintOutcome.NO_BOARD);
    }

    @Test
    void uneErreurDeJiraNEstPasUnResultat() {
        jira.stubFor(get(urlPathEqualTo("/rest/agile/1.0/board")).willReturn(aResponse().withStatus(500)));
        assertThatThrownBy(() -> client.read(endpoint(), "SPR")).isInstanceOf(IssueTrackerException.class);
    }

    @Test
    void uneCleDeProjetInvalideEstRefusee() {
        assertThatThrownBy(() -> client.read(endpoint(), "spr) or 1=1")).isInstanceOf(IllegalArgumentException.class);
    }
}
