package fr.kawamind.application.feature;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.kawamind.application.settings.ConfluenceAccess;
import fr.kawamind.domain.consent.ConsentService;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.feature.FeatureMode;
import fr.kawamind.domain.feature.FeaturePageRef;
import fr.kawamind.domain.feature.FeatureReason;
import fr.kawamind.domain.feature.FeatureState;
import fr.kawamind.domain.feature.StoryFeature;
import fr.kawamind.domain.jira.IssueTrackerException;
import fr.kawamind.domain.jira.JiraEndpoint;
import fr.kawamind.domain.port.EpicLookup;
import fr.kawamind.domain.port.SecretStore;
import fr.kawamind.domain.session.Session;
import fr.kawamind.domain.settings.ConfluenceSettings;
import fr.kawamind.domain.settings.SecretPersistence;
import fr.kawamind.support.FakeConfluenceClient;
import fr.kawamind.support.InMemoryConfluenceSettings;
import fr.kawamind.support.InMemoryFeatures;
import fr.kawamind.support.JiraWorld;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** 029 (R1, R2, R4, R7, FR-006) : feature d'une story par l'Epic du ticket et la page vers laquelle il pointe. */
class ResolveStoryFeatureTest {

    static final String WIKI = FakeConfluenceClient.SERVER;
    static final Instant NOV = Instant.parse("2026-11-28T10:00:00Z");

    /** Epics simulés : lien d'Epic par ticket, Epics lisibles, liens distants. */
    static final class FakeEpics implements EpicLookup {
        final Map<String, String> epicOf = new HashMap<>();
        final Map<String, Epic> epics = new HashMap<>();
        final Map<String, List<String>> links = new HashMap<>();
        final List<String> forbidden = new ArrayList<>();
        boolean down;

        @Override
        public Optional<String> epicKeyOf(JiraEndpoint endpoint, String issueKey) {
            if (down) {
                throw new IssueTrackerException(IssueTrackerException.Kind.UNREACHABLE, "down");
            }
            return Optional.ofNullable(epicOf.get(issueKey));
        }

        @Override
        public Epic epic(JiraEndpoint endpoint, String epicKey) {
            if (forbidden.contains(epicKey)) {
                throw new IssueTrackerException(IssueTrackerException.Kind.FORBIDDEN, "403");
            }
            return epics.get(epicKey);
        }

        @Override
        public List<String> remoteLinks(JiraEndpoint endpoint, String epicKey) {
            return links.getOrDefault(epicKey, List.of());
        }
    }

    final JiraWorld w = new JiraWorld();
    final FakeEpics epics = new FakeEpics();
    final FakeConfluenceClient wiki = new FakeConfluenceClient();
    final InMemoryConfluenceSettings confluenceSettings = new InMemoryConfluenceSettings();
    final InMemoryFeatures store = new InMemoryFeatures();
    final List<Runnable> later = new ArrayList<>();
    final ConfluenceAccess confluence = new ConfluenceAccess(confluenceSettings, w.secrets);
    final ReadFeaturePage pages = new ReadFeaturePage(confluence, wiki, store, w.clock);
    final ResolveStoryFeature resolve = new ResolveStoryFeature(w.sessions, w.tickets, w.jira, epics, confluence, wiki,
            pages, store, w.clock, later::add);

    Session story;

    @BeforeEach
    void setUp() {
        w.configureJira().grant(ConsentService.JIRA);
        confluenceSettings.save(ConfluenceSettings.create(WIKI, null, false, SecretPersistence.KEYCHAIN));
        w.secrets.put(SecretStore.CONFLUENCE_PAT, "PAT");
        story = w.generatedSession();
        w.link(story, "AUR-1", "Réserver une salle");
        epics.epicOf.put("AUR-1", "FEAT-12");
        epics.epics.put("FEAT-12", new EpicLookup.Epic("FEAT-12", "Réservation de salles", ""));
        wiki.page("123456", null, "Feature — Réservation", 7, NOV, "Annulation 24 h avant.");
        wiki.page("777", null, "Annexe", 1, NOV, "Annexe.");
    }

    StoryFeature run() {
        return resolve.run(story.projectId(), story.id());
    }

    static String page(String id) {
        return WIKI + "/pages/viewpage.action?pageId=" + id;
    }

    @Test
    void unLienDistantVersUnePageDonneLaFeature() {
        epics.links.put("FEAT-12", List.of(page("123456")));
        StoryFeature f = run();
        assertThat(f.state()).isEqualTo(FeatureState.FOUND);
        assertThat(f.mode()).isEqualTo(FeatureMode.AUTO);
        assertThat(f.epicKey()).isEqualTo("FEAT-12");
        assertThat(f.epicSummary()).isEqualTo("Réservation de salles");
        assertThat(f.page()).isEqualTo(new FeaturePageRef("123456", "Feature — Réservation"));
        assertThat(store.find(story.id())).contains(f);
        // la page est déjà lue pour la rédaction
        assertThat(store.find(story.projectId(), "123456")).isPresent();
    }

    @Test
    void sansLienDistantLaDescriptionDeLEpicSert() {
        epics.epics.put("FEAT-12", new EpicLookup.Epic("FEAT-12", "Réservation",
                "Voir [la feature|" + page("123456") + "] et https://jira.example.com/browse/FEAT-1."));
        assertThat(run().page().pageId()).isEqualTo("123456");
    }

    @Test
    void plusieursPagesAucuneNEstRetenue() {
        epics.links.put("FEAT-12", List.of(page("123456"), page("777"), page("123456")));
        StoryFeature f = run();
        assertThat(f.state()).isEqualTo(FeatureState.AMBIGUOUS);
        assertThat(f.page()).isNull();
        assertThat(f.transmissible()).isFalse();
        assertThat(f.candidates()).extracting(FeaturePageRef::pageId).containsExactly("123456", "777");
        assertThat(f.candidates()).extracting(FeaturePageRef::title).containsExactly("Feature — Réservation", "Annexe");
    }

    @Test
    void chaqueAbsenceASaRaison() {
        epics.links.put("FEAT-12", List.of("https://autre-wiki.example.org/pages/viewpage.action?pageId=5"));
        assertThat(run().reason()).isEqualTo(FeatureReason.OTHER_HOST);
        epics.links.put("FEAT-12", List.of("https://intranet.example.com/accueil"));
        assertThat(run().reason()).isEqualTo(FeatureReason.NO_PAGE);
        epics.forbidden.add("FEAT-12");
        StoryFeature unreadable = run();
        assertThat(unreadable.reason()).isEqualTo(FeatureReason.EPIC_UNREADABLE);
        assertThat(unreadable.epicKey()).isEqualTo("FEAT-12");
        epics.epicOf.remove("AUR-1");
        assertThat(run().reason()).isEqualTo(FeatureReason.NO_EPIC);
        w.tickets.delete(story.id());
        assertThat(run().reason()).isEqualTo(FeatureReason.NO_TICKET);
    }

    @Test
    void sansJiraNiConfluenceLaRaisonLeDit() {
        confluenceSettings.delete();
        assertThat(run().reason()).isEqualTo(FeatureReason.CONFLUENCE_NOT_CONFIGURED);
        w.settings.deleteJira();
        assertThat(run().reason()).isEqualTo(FeatureReason.JIRA_NOT_CONFIGURED);
    }

    @Test
    void unePageSupprimeeEstIllisible() {
        epics.links.put("FEAT-12", List.of(page("404")));
        wiki.nodes.remove("404");
        StoryFeature f = run();
        assertThat(f.state()).isIn(FeatureState.UNREADABLE, FeatureState.NONE);
        assertThat(f.transmissible()).isFalse();
    }

    @Test
    void unChoixOuUnEcartLEmporteSurLEpic() {
        epics.links.put("FEAT-12", List.of(page("123456")));
        store.save(StoryFeature.chosen(story.id(), new FeaturePageRef("777", "Annexe"), w.clock.now()));
        StoryFeature chosen = run();
        assertThat(chosen.mode()).isEqualTo(FeatureMode.CHOSEN);
        assertThat(chosen.page().pageId()).isEqualTo("777");
        store.save(StoryFeature.excluded(story.id(), w.clock.now()));
        assertThat(run().state()).isEqualTo(FeatureState.EXCLUDED);
    }

    @Test
    void jiraInjoignableLaDerniereResolutionReste() {
        epics.links.put("FEAT-12", List.of(page("123456")));
        StoryFeature before = run();
        epics.down = true;
        w.clock.advance(Duration.ofMinutes(10));
        StoryFeature after = run();
        assertThat(after.page()).isEqualTo(before.page());
        assertThat(after.state()).isEqualTo(FeatureState.FOUND);
    }

    @Test
    void laPremiereOuvertureResoutLesSuivantesRafraichissentEnArrierePlan() {
        epics.links.put("FEAT-12", List.of(page("123456")));
        ResolveStoryFeature.Current first = resolve.current(story.projectId(), story.id());
        assertThat(first.feature().state()).isEqualTo(FeatureState.FOUND);
        assertThat(first.refreshing()).isFalse();
        assertThat(resolve.current(story.projectId(), story.id()).refreshing()).isFalse();
        assertThat(later).isEmpty();
        // l'Epic change ; cinq minutes plus tard, la résolution repart en arrière-plan (R7, FR-019)
        epics.epicOf.put("AUR-1", "FEAT-20");
        epics.epics.put("FEAT-20", new EpicLookup.Epic("FEAT-20", "Autre", ""));
        epics.links.put("FEAT-20", List.of(page("777")));
        w.clock.advance(Duration.ofMinutes(6));
        ResolveStoryFeature.Current stale = resolve.current(story.projectId(), story.id());
        assertThat(stale.refreshing()).isTrue();
        assertThat(stale.feature().epicKey()).isEqualTo("FEAT-12");
        assertThat(later).hasSize(1);
        later.getFirst().run();
        assertThat(store.find(story.id()).orElseThrow().epicKey()).isEqualTo("FEAT-20");
    }

    @Test
    void uneStoryDUnAutreProjetEstIntrouvable() {
        assertThatThrownBy(() -> resolve.current(UUID.randomUUID(), story.id())).isInstanceOf(DomainException.class);
    }
}
