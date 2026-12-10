package fr.kawamind.application.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.project.Project;
import fr.kawamind.domain.question.Questionnaire;
import fr.kawamind.domain.session.Need;
import fr.kawamind.domain.session.Session;
import fr.kawamind.domain.session.StoryNature;
import fr.kawamind.support.FixedClock;
import fr.kawamind.support.InMemorySessions;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** 030 (R11) : la nature se dit ou se change ; les versions ne changent pas. */
class ChangeStoryNatureTest {

    final InMemorySessions sessions = new InMemorySessions();
    final FixedClock clock = new FixedClock(Instant.parse("2026-12-08T10:00:00Z"));
    final ChangeStoryNature change = new ChangeStoryNature(sessions, clock);

    @Test
    void laNatureChangeEtLaSessionEstSauvegardee() {
        Session s = Session.start(UUID.randomUUID(), Project.DEFAULT_ID,
                Need.of("Migrer la CD des modules vers GitLab CI et Helm sans coupure des livraisons."), null,
                Instant.EPOCH);
        sessions.save(s, Questionnaire.empty());

        Session changed = change.run(s.id(), StoryNature.TECHNICAL);

        assertThat(changed.nature()).isEqualTo(StoryNature.TECHNICAL);
        assertThat(changed.updatedAt()).isEqualTo(clock.now());
        assertThat(sessions.find(s.id()).orElseThrow().nature()).isEqualTo(StoryNature.TECHNICAL);
        assertThat(sessions.questionnaire(s.id())).isPresent();
    }

    @Test
    void sessionIntrouvableOuNatureAbsente() {
        assertThatThrownBy(() -> change.run(UUID.randomUUID(), StoryNature.TECHNICAL))
                .isInstanceOfSatisfying(DomainException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
        assertThatThrownBy(() -> change.run(UUID.randomUUID(), null))
                .isInstanceOfSatisfying(DomainException.class,
                        e -> assertThat(e.code()).isEqualTo(ErrorCode.VALIDATION_FAILED));
    }
}
