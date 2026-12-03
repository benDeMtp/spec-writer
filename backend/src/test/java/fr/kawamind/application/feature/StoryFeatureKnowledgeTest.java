package fr.kawamind.application.feature;

import static org.assertj.core.api.Assertions.assertThat;

import fr.kawamind.application.settings.ConfluenceAccess;
import fr.kawamind.domain.feature.FeaturePageRef;
import fr.kawamind.domain.feature.FeatureState;
import fr.kawamind.domain.feature.StoryFeature;
import fr.kawamind.domain.knowledge.Reliability;
import fr.kawamind.domain.knowledge.ReliabilitySettings;
import fr.kawamind.domain.knowledge.SourceOrigin;
import fr.kawamind.domain.port.SecretStore;
import fr.kawamind.domain.settings.ConfluenceSettings;
import fr.kawamind.domain.settings.SecretPersistence;
import fr.kawamind.support.FakeConfluenceClient;
import fr.kawamind.support.FixedClock;
import fr.kawamind.support.InMemoryConfluenceSettings;
import fr.kawamind.support.InMemoryFeatures;
import fr.kawamind.support.InMemoryReliability;
import fr.kawamind.support.InMemorySecrets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** 029 (R5, R6, R8) : feature prête à transmettre, avec sa fiabilité de projet ; illisible, plus rien. */
class StoryFeatureKnowledgeTest {

    static final UUID P = UUID.randomUUID();
    static final UUID STORY = UUID.randomUUID();
    static final Instant NOV = Instant.parse("2026-11-28T10:00:00Z");
    static final String REF = FakeConfluenceClient.SERVER + "/pages/viewpage.action?pageId=42";

    final FakeConfluenceClient wiki = new FakeConfluenceClient();
    final InMemoryConfluenceSettings settings = new InMemoryConfluenceSettings();
    final InMemorySecrets secrets = new InMemorySecrets();
    final InMemoryFeatures store = new InMemoryFeatures();
    final InMemoryReliability reliability = new InMemoryReliability();
    final FixedClock clock = new FixedClock(Instant.parse("2026-12-02T09:00:00Z"));
    final ReadFeaturePage pages = new ReadFeaturePage(new ConfluenceAccess(settings, secrets), wiki, store, clock);
    final StoryFeatureKnowledge knowledge = new StoryFeatureKnowledge(store, pages, reliability, clock, store);

    @BeforeEach
    void setUp() {
        settings.save(ConfluenceSettings.create(FakeConfluenceClient.SERVER, null, false, SecretPersistence.KEYCHAIN));
        secrets.put(SecretStore.CONFLUENCE_PAT, "PAT");
        wiki.page("42", null, "Réservation", 3, NOV, "Annulation 24 h avant.");
    }

    @Test
    void uneFeatureChoisiePartAvecSaSourceEtLeNiveauDuProjet() {
        store.save(StoryFeature.chosen(STORY, new FeaturePageRef("42", "Réservation"), clock.now()));
        reliability.save(ReliabilitySettings.defaults(P).with(SourceOrigin.FEATURE, Reliability.TO_CONFIRM));
        StoryFeatures.FeatureText f = knowledge.forStory(P, STORY, 5_000).orElseThrow();
        assertThat(f.ref()).isEqualTo(REF);
        assertThat(f.text()).contains("Annulation 24 h avant.");
        assertThat(f.truncated()).isFalse();
        assertThat(f.provenance().origin()).isEqualTo(SourceOrigin.FEATURE);
        assertThat(f.provenance().level()).isEqualTo(Reliability.TO_CONFIRM);
        assertThat(f.verified()).isTrue();
        // la page lue s'explore entière, par sa référence seulement
        assertThat(knowledge.whole(P, REF)).hasValueSatisfying(r -> assertThat(r.text()).contains("Annulation"));
        assertThat(knowledge.whole(P, REF + "&x=1")).isEmpty();
        assertThat(knowledge.whole(UUID.randomUUID(), REF)).isEmpty();
    }

    @Test
    void rienSansFeatureTransmissible() {
        assertThat(knowledge.forStory(P, STORY, 5_000)).isEmpty();
        store.save(StoryFeature.ambiguous(STORY, new StoryFeature.Epic("FEAT-1", "x"),
                List.of(new FeaturePageRef("42", "R")), clock.now()));
        assertThat(knowledge.forStory(P, STORY, 5_000)).isEmpty();
        assertThat(knowledge.forStory(P, STORY, 0)).isEmpty();
    }

    @Test
    void unePageSupprimeeRendLaFeatureIllisible() {
        store.save(StoryFeature.chosen(STORY, new FeaturePageRef("99", "Disparue"), clock.now()));
        assertThat(knowledge.forStory(P, STORY, 5_000)).isEmpty();
        assertThat(store.find(STORY).orElseThrow().state()).isEqualTo(FeatureState.UNREADABLE);
    }
}
