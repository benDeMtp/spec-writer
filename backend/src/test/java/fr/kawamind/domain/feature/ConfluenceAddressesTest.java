package fr.kawamind.domain.feature;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** 029 (R2) : adresses de pages Confluence citées par la description d'un Epic. */
class ConfluenceAddressesTest {

    @Test
    void liensWikiEtAdressesNuesDansLOrdreSansDoublon() {
        String text = """
                Voir [la feature|https://wiki.example/pages/viewpage.action?pageId=42] puis
                https://wiki.example/display/FEAT/R%C3%A9servation, et https://wiki.example/spaces/FEAT/pages/77/Regles.
                Ticket : https://jira.example/browse/FEAT-1 ; encore https://wiki.example/pages/viewpage.action?pageId=42""";
        assertThat(ConfluenceAddresses.in(text)).containsExactly(
                "https://wiki.example/pages/viewpage.action?pageId=42",
                "https://wiki.example/display/FEAT/R%C3%A9servation",
                "https://wiki.example/spaces/FEAT/pages/77/Regles");
        assertThat(ConfluenceAddresses.in(null)).isEmpty();
    }

    @Test
    void memeHote() {
        assertThat(ConfluenceAddresses.sameHost("https://WIKI.example/x", "https://wiki.example/confluence")).isTrue();
        assertThat(ConfluenceAddresses.sameHost("https://autre.example/x", "https://wiki.example")).isFalse();
        assertThat(ConfluenceAddresses.sameHost("pas une adresse", "https://wiki.example")).isFalse();
    }
}
