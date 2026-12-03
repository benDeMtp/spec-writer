package fr.kawamind.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import fr.kawamind.domain.feature.FeaturePage;
import fr.kawamind.domain.feature.FeaturePageRef;
import fr.kawamind.domain.feature.FeatureReason;
import fr.kawamind.domain.feature.StoryFeature;
import fr.kawamind.domain.port.FeaturePageRepository;
import fr.kawamind.domain.port.StoryFeatureRepository;
import fr.kawamind.domain.port.SessionRepository;
import fr.kawamind.domain.project.Project;
import fr.kawamind.domain.question.Questionnaire;
import fr.kawamind.domain.session.Need;
import fr.kawamind.domain.session.Session;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** 029 (R3, R4) : feature d'une story et texte d'une page de feature, relus à l'identique. */
@QuarkusTest
@org.junit.jupiter.api.parallel.Isolated
class StoryFeaturePersistenceIT {

    static final Instant T0 = Instant.parse("2026-12-02T09:00:00Z");

    @Inject
    StoryFeatureRepository features;

    @Inject
    FeaturePageRepository pages;

    @Inject
    SessionRepository sessions;

    UUID story() {
        Session s = Session.start(UUID.randomUUID(), Project.DEFAULT_ID,
                Need.of("Les assistantes doivent pouvoir réserver une salle de réunion pour un comité."), null, T0);
        sessions.save(s, Questionnaire.empty());
        return s.id();
    }

    @Test
    void laFeatureDUneStorySeRelitALIdentique() {
        UUID story = story();
        StoryFeature ambiguous = StoryFeature.ambiguous(story, new StoryFeature.Epic("FEAT-12", "Réservation"),
                List.of(new FeaturePageRef("1", "Une"), new FeaturePageRef("2", "Deux")), T0);
        features.save(ambiguous);
        assertThat(features.find(story)).contains(ambiguous);
        StoryFeature none = StoryFeature.none(story, FeatureReason.NO_EPIC, null, T0.plusSeconds(1));
        features.save(none);
        assertThat(features.find(story)).contains(none);
        assertThat(features.find(UUID.randomUUID())).isEmpty();
    }

    @Test
    void laPageLueSeRelitALIdentique() {
        UUID project = Project.DEFAULT_ID;
        FeaturePage page = new FeaturePage(project, "123456", "Feature", 7, T0,
                List.of(new FeaturePage.Section("regles", "Règles", "Annulation 24 h avant.")), T0, T0);
        pages.save(page);
        assertThat(pages.find(project, "123456")).contains(page);
        pages.save(page.verified(T0.plusSeconds(90)));
        assertThat(pages.find(project, "123456").orElseThrow().verifiedAt()).isEqualTo(T0.plusSeconds(90));
    }
}
