package fr.kawamind.infrastructure.web;

import static org.assertj.core.api.Assertions.assertThat;

import fr.kawamind.application.session.SessionSnapshot;
import fr.kawamind.domain.jira.LinkedJiraTicket;
import fr.kawamind.domain.project.Project;
import fr.kawamind.domain.question.Questionnaire;
import fr.kawamind.domain.session.Need;
import fr.kawamind.domain.session.Session;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** 026 (R2, data-model « Vues ») : une story sans version est dite non rédigée, avec le texte de son ticket. */
class SessionViewsStoryTest {

    static final Instant T0 = Instant.parse("2026-11-30T09:00:00Z");
    static final Need NEED = Need.of("Les commerciaux doivent être alertés d'un conflit d'agenda avec une tâche.");

    @Test
    void storyRepriseTelleQuelleNonRedigeeAvecLeTexteDuTicket() {
        Session s = Session.importedAsIs(UUID.randomUUID(), Project.DEFAULT_ID, NEED, "Conflits", T0);
        LinkedJiraTicket t = LinkedJiraTicket.asIs(s.id(), "AUR-7", "https://jira/browse/AUR-7", "Story", T0, "h",
                "Texte **entier** du ticket", T0);
        SessionViews.SessionDetail d = SessionViews.detail(
                new SessionSnapshot(s, Questionnaire.empty(), List.of(), null), 0, t, null, null, true);
        assertThat(d.written()).isFalse();
        assertThat(d.latestVersion()).isNull();
        assertThat(d.ticketText()).isEqualTo("Texte **entier** du ticket");
        assertThat(d.ticketChanged()).isTrue();

        SessionViews.SessionDetail redigee = SessionViews.detail(
                new SessionSnapshot(s.generated(T0), Questionnaire.empty(), List.of(), null), 1, t);
        assertThat(redigee.written()).isTrue();
        assertThat(redigee.ticketChanged()).isFalse();
    }

    @Test
    void sansTicketNiTexte() {
        Session s = Session.start(UUID.randomUUID(), Project.DEFAULT_ID, NEED, null, T0);
        SessionViews.SessionDetail d = SessionViews.detail(
                new SessionSnapshot(s, Questionnaire.empty(), List.of(), null), 0, null);
        assertThat(d.ticketText()).isNull();
        assertThat(d.written()).isFalse();
        assertThat(SessionViews.summary(s, 0, null, fr.kawamind.domain.session.ImplementationStatus.DRAFT).written())
                .isFalse();
        assertThat(SessionViews.summary(s, 2, null, fr.kawamind.domain.session.ImplementationStatus.DRAFT).written())
                .isTrue();
    }
}
