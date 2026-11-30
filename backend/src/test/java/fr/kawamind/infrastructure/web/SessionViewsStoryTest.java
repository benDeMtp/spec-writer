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

    /** 027 : la liste dit l'étape, l'action suivante et la date de dernière activité de chaque story. */
    @Test
    void listeAvecEtapeActionEtActivite() {
        Session s = Session.importedAsIs(UUID.randomUUID(), Project.DEFAULT_ID, NEED, "Conflits", T0);
        LinkedJiraTicket t = LinkedJiraTicket.asIs(s.id(), "AUR-7", "https://jira/browse/AUR-7", "Story", T0, "h", "x", T0);
        var listing = new fr.kawamind.domain.session.SessionListing(s.id(), s.projectId(), s.name(), s.state(),
                s.updatedAt(), true, fr.kawamind.domain.session.ImplementationStatus.DRAFT);
        Instant later = T0.plusSeconds(60);
        var e = new fr.kawamind.application.session.ManageSessions.Entry(listing, 0, later);

        SessionViews.SessionSummary sans = SessionViews.summary(e, t, null, false, false);
        assertThat(sans.stage()).isEqualTo("NOT_WRITTEN");
        assertThat(sans.nextAction()).isEqualTo("WRITE");
        assertThat(sans.lastActivityAt()).isEqualTo(later);

        assertThat(SessionViews.summary(e, t, null, true, false).stage()).isEqualTo("TICKET_CHANGED");
        assertThat(SessionViews.summary(e, t, null, false, true).stage()).isEqualTo("JIRA_LINK_LOST");
        var redigee = new fr.kawamind.application.session.ManageSessions.Entry(listing, 2, later);
        assertThat(SessionViews.summary(redigee, t.localAhead(), null, false, false).nextAction()).isEqualTo("SEND_TO_JIRA");
        assertThat(SessionViews.summary(redigee, null, null, false, false).stage()).isEqualTo("WRITTEN");
    }
}
