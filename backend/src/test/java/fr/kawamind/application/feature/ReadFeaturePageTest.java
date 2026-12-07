package fr.kawamind.application.feature;

import static org.assertj.core.api.Assertions.assertThat;

import fr.kawamind.application.settings.ConfluenceAccess;
import fr.kawamind.domain.port.ConfluenceClient.Failure;
import fr.kawamind.domain.port.SecretStore;
import fr.kawamind.domain.settings.ConfluenceSettings;
import fr.kawamind.domain.settings.SecretPersistence;
import fr.kawamind.support.FakeConfluenceClient;
import fr.kawamind.support.FixedClock;
import fr.kawamind.support.InMemoryConfluenceSettings;
import fr.kawamind.support.InMemoryFeatures;
import fr.kawamind.support.InMemorySecrets;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** 029 (R3, R8) : page de feature lue hors index, en cache par version, vérifiée au plus chaque minute. */
class ReadFeaturePageTest {

    static final UUID P = UUID.randomUUID();
    static final Instant NOV = Instant.parse("2026-11-28T10:00:00Z");

    final FakeConfluenceClient wiki = new FakeConfluenceClient();
    final InMemoryConfluenceSettings settings = new InMemoryConfluenceSettings();
    final InMemorySecrets secrets = new InMemorySecrets();
    final InMemoryFeatures store = new InMemoryFeatures();
    final FixedClock clock = new FixedClock(Instant.parse("2026-12-02T09:00:00Z"));
    final ReadFeaturePage read = new ReadFeaturePage(new ConfluenceAccess(settings, secrets), wiki, store, clock);

    @BeforeEach
    void setUp() {
        settings.save(ConfluenceSettings.create(FakeConfluenceClient.SERVER, null, false, SecretPersistence.KEYCHAIN));
        secrets.put(SecretStore.CONFLUENCE_PAT, "PAT");
        wiki.page("42", null, "Feature — Réservation", 7, NOV, "Annulation 24 h avant.");
    }

    @Test
    void laPageEstLueUneFoisPuisServieParLeCacheTantQueSaVersionNeChangePas() {
        ReadFeaturePage.Outcome first = read.read(P, "42");
        assertThat(first.status()).isEqualTo(ReadFeaturePage.Status.READ);
        assertThat(first.verified()).isTrue();
        assertThat(first.page().fullText()).contains("Annulation 24 h avant.");
        assertThat(first.page().version()).isEqualTo(7);
        // dans la minute : ni vérification ni lecture
        wiki.calls.clear();
        read.read(P, "42");
        assertThat(wiki.calls).isEmpty();
        // après la minute : vérification de version seule
        clock.advance(Duration.ofSeconds(90));
        read.read(P, "42");
        assertThat(wiki.calls).containsExactly("page 42");
    }

    @Test
    void unePageModifieeEstRelue() {
        read.read(P, "42");
        wiki.page("42", null, "Feature — Réservation", 8, NOV.plusSeconds(3600), "Annulation 48 h avant.");
        clock.advance(Duration.ofMinutes(2));
        ReadFeaturePage.Outcome after = read.read(P, "42");
        assertThat(after.page().version()).isEqualTo(8);
        assertThat(after.page().fullText()).contains("48 h");
    }

    @Test
    void confluenceInjoignableLeCacheSertNonVerifie() {
        read.read(P, "42");
        clock.advance(Duration.ofMinutes(2));
        wiki.down = Failure.UNREACHABLE;
        ReadFeaturePage.Outcome off = read.read(P, "42");
        assertThat(off.status()).isEqualTo(ReadFeaturePage.Status.READ);
        assertThat(off.verified()).isFalse();
        assertThat(read.read(P, "99").status()).isEqualTo(ReadFeaturePage.Status.UNAVAILABLE);
    }

    @Test
    void unePageSupprimeeOuProtegeeEstIllisible() {
        assertThat(read.read(P, "404").status()).isEqualTo(ReadFeaturePage.Status.UNREADABLE);
        wiki.forbidden.add("42");
        assertThat(read.read(P, "42").status()).isEqualTo(ReadFeaturePage.Status.UNREADABLE);
    }

    @Test
    void sansConfluenceRienNEstLu() {
        settings.delete();
        assertThat(read.read(P, "42").status()).isEqualTo(ReadFeaturePage.Status.NOT_CONFIGURED);
        assertThat(read.ref("42")).isEmpty();
    }
}
