package fr.kawamind.application.feature;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.kawamind.application.settings.ConfluenceAccess;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.feature.FeatureMode;
import fr.kawamind.domain.feature.FeatureReason;
import fr.kawamind.domain.feature.FeatureState;
import fr.kawamind.domain.feature.StoryFeature;
import fr.kawamind.domain.port.ConfluenceClient.Failure;
import fr.kawamind.domain.port.SecretStore;
import fr.kawamind.domain.session.Session;
import fr.kawamind.domain.settings.ConfluenceSettings;
import fr.kawamind.domain.settings.SecretPersistence;
import fr.kawamind.support.FakeConfluenceClient;
import fr.kawamind.support.InMemoryConfluenceSettings;
import fr.kawamind.support.InMemoryFeatures;
import fr.kawamind.support.JiraWorld;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** 029 (US3, R10) : choisir une page par adresse ou identifiant, écarter, revenir à l'automatique. */
class ChooseStoryFeatureTest {

    static final String WIKI = FakeConfluenceClient.SERVER;

    final JiraWorld w = new JiraWorld();
    final FakeConfluenceClient wiki = new FakeConfluenceClient();
    final InMemoryConfluenceSettings settings = new InMemoryConfluenceSettings();
    final InMemoryFeatures store = new InMemoryFeatures();
    final ConfluenceAccess confluence = new ConfluenceAccess(settings, w.secrets);
    final ReadFeaturePage pages = new ReadFeaturePage(confluence, wiki, store, w.clock);
    final List<Runnable> later = new ArrayList<>();
    final ResolveStoryFeatureTest.FakeEpics epics = new ResolveStoryFeatureTest.FakeEpics();
    final ResolveStoryFeature resolve = new ResolveStoryFeature(w.sessions, w.tickets, w.jira, epics, confluence, wiki,
            pages, store, w.clock, later::add);
    final ChooseStoryFeature choose = new ChooseStoryFeature(resolve, confluence, wiki, pages, store, w.clock);

    Session story;

    @BeforeEach
    void setUp() {
        settings.save(ConfluenceSettings.create(WIKI, null, false, SecretPersistence.KEYCHAIN));
        w.secrets.put(SecretStore.CONFLUENCE_PAT, "PAT");
        story = w.generatedSession();
        wiki.page("42", null, "Feature — Réservation", 3, Instant.parse("2026-11-28T10:00:00Z"), "Texte.");
    }

    @Test
    void choixParAdresseOuParIdentifiant() {
        StoryFeature chosen = choose.choose(null, story.id(), WIKI + "/pages/viewpage.action?pageId=42", null);
        assertThat(chosen.mode()).isEqualTo(FeatureMode.CHOSEN);
        assertThat(chosen.page().title()).isEqualTo("Feature — Réservation");
        assertThat(store.find(story.id())).contains(chosen);
        assertThat(choose.choose(null, story.id(), null, "42").page().pageId()).isEqualTo("42");
    }

    @Test
    void lesAdressesRefuseesDisentPourquoi() {
        assertThatThrownBy(() -> choose.choose(null, story.id(), "https://ailleurs.example/pages/viewpage.action?pageId=1",
                null)).extracting(ChooseStoryFeatureTest::text).asString().contains("OTHER_HOST");
        assertThatThrownBy(() -> choose.choose(null, story.id(), null, "404")).extracting(ChooseStoryFeatureTest::text).asString().contains("ACCESS_DENIED");
        assertThatThrownBy(() -> choose.choose(null, story.id(), null, "4a")).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> choose.choose(null, story.id(), "x", "42")).isInstanceOf(DomainException.class);
        wiki.down = Failure.UNREACHABLE;
        assertThatThrownBy(() -> choose.choose(null, story.id(), null, "42")).extracting(ChooseStoryFeatureTest::text).asString().contains("UNREACHABLE");
        settings.delete();
        assertThatThrownBy(() -> choose.choose(null, story.id(), null, "42"))
                .extracting(e -> ((DomainException) e).code()).isEqualTo(ErrorCode.CONFLUENCE_NOT_CONFIGURED);
    }

    static String text(Throwable e) {
        return ((DomainException) e).userMessage();
    }

    @Test
    void ecarterPuisRevenirALAutomatique() {
        choose.choose(null, story.id(), null, "42");
        assertThat(choose.exclude(null, story.id()).state()).isEqualTo(FeatureState.EXCLUDED);
        StoryFeature back = choose.automatic(null, story.id());
        assertThat(back.mode()).isEqualTo(FeatureMode.AUTO);
        assertThat(back.reason()).isEqualTo(FeatureReason.NO_TICKET);
    }
}
