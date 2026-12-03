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
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** 029 (R1, R2) : Epic d'un ticket par son lien d'Epic ou son parent, et liens distants de l'Epic. */
@QuarkusTest
@org.junit.jupiter.api.parallel.Isolated
class JiraEpicIT {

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
        client.forgetEpicLinkFields();
    }

    static JiraEndpoint endpoint() {
        return new JiraEndpoint("http://127.0.0.1:" + jira.port(), "TEST-JIRA-PAT", null);
    }

    private static void epicLinkField() {
        jira.stubFor(get(urlPathEqualTo("/rest/api/2/field")).willReturn(okJson("""
                [{"id":"summary","name":"Summary","schema":{"type":"string","system":"summary"}},
                 {"id":"customfield_10101","name":"Lien d'Epic",
                  "schema":{"type":"any","custom":"com.pyxis.greenhopper.jira:gh-epic-link","customId":10101}}]""")));
    }

    @Test
    void lEpicVientDuLienDEpicMemeDansUnAutreProjet() {
        epicLinkField();
        jira.stubFor(get(urlPathEqualTo("/rest/api/2/issue/AUR-1"))
                .withQueryParam("fields", equalTo("parent,issuetype,customfield_10101")).willReturn(okJson("""
                        {"key":"AUR-1","fields":{"issuetype":{"name":"Story","subtask":false},
                         "customfield_10101":"FEAT-12"}}""")));
        assertThat(client.epicKeyOf(endpoint(), "AUR-1")).contains("FEAT-12");
        // le champ est retrouvé une seule fois
        assertThat(client.epicKeyOf(endpoint(), "AUR-1")).contains("FEAT-12");
        jira.verify(1, getRequestedFor(urlPathEqualTo("/rest/api/2/field")));
    }

    @Test
    void sansLienDEpicLeParentEpicConvient() {
        jira.stubFor(get(urlPathEqualTo("/rest/api/2/field")).willReturn(okJson("[]")));
        jira.stubFor(get(urlPathEqualTo("/rest/api/2/issue/AUR-2")).willReturn(okJson("""
                {"key":"AUR-2","fields":{"issuetype":{"name":"Story","subtask":false},
                 "parent":{"key":"FEAT-3","fields":{"issuetype":{"name":"Epic","subtask":false}}}}}""")));
        assertThat(client.epicKeyOf(endpoint(), "AUR-2")).contains("FEAT-3");
    }

    @Test
    void uneSousTachePorteLEpicParSonParent() {
        epicLinkField();
        jira.stubFor(get(urlPathEqualTo("/rest/api/2/issue/AUR-5")).willReturn(okJson("""
                {"key":"AUR-5","fields":{"issuetype":{"name":"Sous-tâche","subtask":true},
                 "parent":{"key":"AUR-4","fields":{"issuetype":{"name":"Story","subtask":false}}}}}""")));
        jira.stubFor(get(urlPathEqualTo("/rest/api/2/issue/AUR-4")).willReturn(okJson("""
                {"key":"AUR-4","fields":{"issuetype":{"name":"Story","subtask":false},
                 "customfield_10101":"FEAT-9"}}""")));
        assertThat(client.epicKeyOf(endpoint(), "AUR-5")).contains("FEAT-9");
    }

    @Test
    void unTicketSansEpicNEnAPas() {
        epicLinkField();
        jira.stubFor(get(urlPathEqualTo("/rest/api/2/issue/AUR-6")).willReturn(okJson("""
                {"key":"AUR-6","fields":{"issuetype":{"name":"Story","subtask":false},"customfield_10101":null,
                 "parent":{"key":"AUR-1","fields":{"issuetype":{"name":"Story","subtask":false}}}}}""")));
        assertThat(client.epicKeyOf(endpoint(), "AUR-6")).isEmpty();
    }

    @Test
    void lEpicSeLitAvecSaDescriptionEtSesLiensDistants() {
        jira.stubFor(get(urlPathEqualTo("/rest/api/2/issue/FEAT-12")).willReturn(okJson("""
                {"key":"FEAT-12","fields":{"summary":"Réservation de salles","issuetype":{"name":"Epic"},
                 "description":"Voir [la feature|https://wiki.example/pages/viewpage.action?pageId=42]"}}""")));
        jira.stubFor(get(urlPathEqualTo("/rest/api/2/issue/FEAT-12/remotelink")).willReturn(okJson("""
                [{"id":1,"object":{"url":"https://wiki.example/pages/viewpage.action?pageId=123456","title":"Feature"}},
                 {"id":2,"object":{"title":"sans adresse"}}]""")));
        assertThat(client.epic(endpoint(), "FEAT-12").summary()).isEqualTo("Réservation de salles");
        assertThat(client.epic(endpoint(), "FEAT-12").description()).contains("pageId=42");
        assertThat(client.remoteLinks(endpoint(), "FEAT-12"))
                .containsExactly("https://wiki.example/pages/viewpage.action?pageId=123456");
    }

    @Test
    void unEpicIllisibleEstUneErreurDeDroits() {
        jira.stubFor(get(urlPathEqualTo("/rest/api/2/issue/FEAT-99")).willReturn(aResponse().withStatus(403)));
        assertThatThrownBy(() -> client.epic(endpoint(), "FEAT-99")).isInstanceOf(IssueTrackerException.class)
                .extracting(e -> ((IssueTrackerException) e).kind()).isEqualTo(IssueTrackerException.Kind.FORBIDDEN);
    }
}
