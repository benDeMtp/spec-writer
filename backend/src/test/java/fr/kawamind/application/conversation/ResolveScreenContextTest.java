package fr.kawamind.application.conversation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.kawamind.application.jira.JiraScope;
import fr.kawamind.domain.conversation.ScreenRef;
import fr.kawamind.domain.conversation.SourceKind;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.jira.JiraLabel;
import fr.kawamind.domain.jira.LinkedJiraTicket;
import fr.kawamind.domain.knowledge.KnowledgeItem;
import fr.kawamind.domain.project.Project;
import fr.kawamind.domain.question.Questionnaire;
import fr.kawamind.domain.session.Need;
import fr.kawamind.domain.session.Session;
import fr.kawamind.support.InMemoryKnowledgeIndex;
import fr.kawamind.support.JiraWorld;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** 028, R5 : ce que l'agent reçoit de l'écran d'où part une question. */
class ResolveScreenContextTest {

    static final Instant T = Instant.parse("2026-11-30T09:00:00Z");

    final JiraWorld w = new JiraWorld();
    final InMemoryKnowledgeIndex index = new InMemoryKnowledgeIndex();
    ResolveScreenContext resolve;

    @BeforeEach
    void setUp() {
        resolve = new ResolveScreenContext(w.sessions, w.versions, w.tickets, index,
                new JiraScope(w.jiraLabels, w.ticketLabels, w.tickets, w.sessions));
    }

    static void refused(ThrowingCallable call, ErrorCode code) {
        assertThatThrownBy(call).isInstanceOfSatisfying(DomainException.class, e -> assertThat(e.code()).isEqualTo(code));
    }

    @Test
    void versionDonneeSesSectionsEnTete() {
        Session s = w.generatedSession();
        ScreenRef ref = ScreenRef.version(s.id(), 1);

        ResolveScreenContext.ScreenContext c = resolve.resolve(Project.DEFAULT_ID, ref, 100_000);

        assertThat(c.label()).isEqualTo(s.name() + ", v1");
        assertThat(c.about()).contains("L'utilisateur regarde").contains(s.name());
        assertThat(c.sources()).isNotEmpty().allSatisfy(f -> {
            assertThat(f.kind()).isEqualTo(SourceKind.SPECIFICATION);
            assertThat(f.ref()).startsWith("spec:" + s.id() + "@v1#");
        });
        assertThat(c.trace().ref()).isEqualTo(s.id() + "@v1");
        assertThat(resolve.label(Project.DEFAULT_ID, ref).label()).isEqualTo(c.label());
    }

    @Test
    void versionTropLongueTitresEnNonCompares() {
        Session s = w.generatedSession();
        ResolveScreenContext.ScreenContext c = resolve.resolve(Project.DEFAULT_ID, ScreenRef.version(s.id(), 1), 10);
        assertThat(c.sources()).isEmpty();
        assertThat(c.notCompared()).isNotEmpty().allSatisfy(t -> assertThat(t).startsWith(s.name() + ", "));
    }

    @Test
    void storyRedigeePrendSaDerniereVersionAvecSaCle() {
        Session s = w.generatedSession();
        w.link(s, "AUR-7", "Description");

        ResolveScreenContext.ScreenContext c = resolve.resolve(Project.DEFAULT_ID, ScreenRef.story(s.id()), 100_000);

        assertThat(c.label()).isEqualTo("Story AUR-7 · " + s.name());
        assertThat(c.sources()).allSatisfy(f -> assertThat(f.ref()).startsWith("spec:" + s.id() + "@v1#"));
    }

    /** 031 (FR-008) : le sprint en cours de la story est dit dans son libellé. */
    @Test
    void sprintEnCoursDitDansLeLibelle() {
        Session s = w.generatedSession();
        w.link(s, "AUR-7", "Description");
        fr.kawamind.support.InMemoryProjectSprints sprints = new fr.kawamind.support.InMemoryProjectSprints();
        sprints.replace(Project.DEFAULT_ID, new fr.kawamind.domain.sprint.SprintSnapshot(
                fr.kawamind.domain.sprint.SprintOutcome.AVAILABLE,
                List.of(new fr.kawamind.domain.sprint.Sprint(412, 7, "Sprint 48", null, null)),
                java.util.Map.of(412L, java.util.Set.of("AUR-7")), T));
        resolve.withSprints(sprints);

        assertThat(resolve.resolve(Project.DEFAULT_ID, ScreenRef.story(s.id()), 100_000).label())
                .isEqualTo("Story AUR-7 · " + s.name() + " (sprint en cours : Sprint 48)");
        assertThat(resolve.label(Project.DEFAULT_ID, ScreenRef.story(s.id())).label())
                .endsWith("(sprint en cours : Sprint 48)");

        sprints.replace(Project.DEFAULT_ID, new fr.kawamind.domain.sprint.SprintSnapshot(
                fr.kawamind.domain.sprint.SprintOutcome.AVAILABLE, List.of(), java.util.Map.of(), T));
        assertThat(resolve.resolve(Project.DEFAULT_ID, ScreenRef.story(s.id()), 100_000).label())
                .isEqualTo("Story AUR-7 · " + s.name());
    }

    @Test
    void storyTechniqueDiteDansLeLibelle() {
        Session s = w.generatedSession();
        w.sessions.save(s.withNature(fr.kawamind.domain.session.StoryNature.TECHNICAL, T), Questionnaire.empty());

        ResolveScreenContext.ScreenContext c = resolve.resolve(Project.DEFAULT_ID, ScreenRef.story(s.id()), 100_000);

        assertThat(c.label()).isEqualTo("Story technique · " + s.name());
    }

    @Test
    void storyPasEncoreRedigeeTexteDuTicketSinonLeBesoin() {
        Session plain = Session.start(w.ids.next(), Project.DEFAULT_ID, Need.of(JiraWorld.NEED), "Salles", T);
        w.sessions.save(plain, Questionnaire.empty());

        ResolveScreenContext.ScreenContext c = resolve.resolve(Project.DEFAULT_ID, ScreenRef.story(plain.id()), 100_000);
        assertThat(c.label()).isEqualTo("Story · Salles");
        assertThat(c.sources()).singleElement().satisfies(f -> {
            assertThat(f.ref()).isEqualTo("spec:" + plain.id());
            assertThat(f.text()).isEqualTo(JiraWorld.NEED);
        });

        Session imported = Session.importedAsIs(w.ids.next(), Project.DEFAULT_ID, Need.of(JiraWorld.NEED), "Conflits", T);
        w.sessions.save(imported, Questionnaire.empty());
        w.tickets.save(LinkedJiraTicket.asIs(imported.id(), "AUR-8", "https://jira/AUR-8", "Story", T, "h",
                "Texte complet du ticket importé tel quel, avec ses règles.", T));
        c = resolve.resolve(Project.DEFAULT_ID, ScreenRef.story(imported.id()), 20);
        assertThat(c.label()).isEqualTo("Story AUR-8 · Conflits");
        assertThat(c.sources()).singleElement().satisfies(f -> assertThat(f.text()).hasSize(20).endsWith("…"));
    }

    @Test
    void ticketJiraDansEtHorsPerimetre() {
        index.save(KnowledgeItem.ticket(Project.DEFAULT_ID, "AUR-9", "Avoirs", "Émettre un avoir.", "À faire", "new",
                "Story", T, T), null, null);

        ResolveScreenContext.ScreenContext in = resolve.resolve(Project.DEFAULT_ID, ScreenRef.issue("AUR-9"), 100_000);
        assertThat(in.label()).isEqualTo("Ticket AUR-9 · Avoirs");
        assertThat(in.outOfScope()).isFalse();
        assertThat(in.sources()).singleElement().satisfies(f -> {
            assertThat(f.kind()).isEqualTo(SourceKind.TICKET);
            assertThat(f.text()).contains("Émettre un avoir.");
        });

        w.jiraLabels.save(Project.DEFAULT_ID, JiraLabel.of("spec-writer"), T);
        ResolveScreenContext.ScreenContext out = resolve.resolve(Project.DEFAULT_ID, ScreenRef.issue("AUR-9"), 100_000);
        assertThat(out.outOfScope()).isTrue();
        assertThat(out.sources()).isEmpty();
        assertThat(out.label()).endsWith("(hors périmètre)");
        assertThat(resolve.label(Project.DEFAULT_ID, ScreenRef.issue("AUR-9")).outOfScope()).isTrue();

        w.ticketLabels.add(Project.DEFAULT_ID, "AUR-9", "spec-writer");
        assertThat(resolve.resolve(Project.DEFAULT_ID, ScreenRef.issue("AUR-9"), 100_000).outOfScope()).isFalse();
    }

    @Test
    void absentOuDUnAutreProjetIntrouvable() {
        Session s = w.generatedSession();
        UUID other = UUID.randomUUID();
        refused(() -> resolve.resolve(other, ScreenRef.story(s.id()), 1000), ErrorCode.NOT_FOUND);
        refused(() -> resolve.label(other, ScreenRef.version(s.id(), 1)), ErrorCode.NOT_FOUND);
        refused(() -> resolve.resolve(Project.DEFAULT_ID, ScreenRef.version(s.id(), 2), 1000), ErrorCode.NOT_FOUND);
        refused(() -> resolve.resolve(Project.DEFAULT_ID, ScreenRef.story(UUID.randomUUID()), 1000), ErrorCode.NOT_FOUND);
        refused(() -> resolve.resolve(Project.DEFAULT_ID, ScreenRef.issue("AUR-404"), 1000), ErrorCode.NOT_FOUND);
    }
}
