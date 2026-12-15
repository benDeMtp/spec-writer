package fr.kawamind.application.sprint;

import static org.assertj.core.api.Assertions.assertThat;

import fr.kawamind.application.sprint.CurrentSprint.Availability;
import fr.kawamind.application.sprint.CurrentSprint.Group;
import fr.kawamind.application.sprint.CurrentSprint.Item;
import fr.kawamind.application.sprint.CurrentSprint.View;
import fr.kawamind.domain.jira.ListedIssue;
import fr.kawamind.domain.session.StoryProgress;
import fr.kawamind.domain.session.StoryProgress.NextAction;
import fr.kawamind.domain.session.StoryProgress.StoryStage;
import fr.kawamind.domain.sprint.Sprint;
import fr.kawamind.domain.sprint.SprintRank;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** T036 (031, US3, research R10) : ce que l'agent lit du sprint en cours. */
class SprintDigestTest {

    static final Instant T = Instant.parse("2026-12-14T08:00:00Z");
    static final Sprint SPRINT = new Sprint(412, 7, "Sprint 48", null, Instant.parse("2026-12-19T12:00:00Z"));

    static ListedIssue issue(String key, String title, String status, String category, UUID session) {
        return new ListedIssue(key, title, status, category, T, ListedIssue.Sync.of(null), session, null, List.of(),
                null);
    }

    @Test
    void ticketAImporterPuisStoryAvecSonEtapeEtSonActionSuivante() {
        Item toImport = new Item(issue("SPR-1", "Relances", "À faire", "new", null), null, SprintRank.TO_IMPORT);
        Item toWrite = new Item(issue("SPR-2", "Tableau", "En cours", "indeterminate", UUID.randomUUID()),
                new StoryProgress(StoryStage.NOT_WRITTEN, NextAction.WRITE), SprintRank.TO_WRITE);

        assertThat(SprintDigest.title(SPRINT, toImport)).isEqualTo("Sprint 48 · SPR-1 · Relances");
        assertThat(SprintDigest.text(SPRINT, toImport)).contains("Sprint 48").contains("fin le 19 décembre 2026")
                .contains("Statut Jira : À faire").contains("aucune story").contains("à importer");
        assertThat(SprintDigest.text(SPRINT, toWrite)).contains("Statut Jira : En cours")
                .contains("étape : Pas encore rédigée").contains("action suivante : Rédiger la spécification");
    }

    @Test
    void ticketTermineEtStorySansActionSuivante() {
        Item done = new Item(issue("SPR-3", "Export", "Terminé", "done", UUID.randomUUID()),
                new StoryProgress(StoryStage.DONE, NextAction.NONE), SprintRank.DONE);
        Sprint open = new Sprint(413, 7, "Sprint 49", null, null);

        assertThat(SprintDigest.text(open, done)).contains("Sprint 49").doesNotContain("fin le")
                .contains("terminé dans Jira").contains("étape : Terminée").doesNotContain("action suivante");
    }

    @Test
    void storyLieeDontLAvancementEstInconnu() {
        Item unknown = new Item(issue("SPR-5", "Archives", "À faire", "new", UUID.randomUUID()), null,
                SprintRank.FOLLOW);
        assertThat(SprintDigest.text(SPRINT, unknown)).contains("story liée").doesNotContain("à importer");
    }

    @Test
    void chaqueResultatSansTicketADitSonMotif() {
        assertThat(SprintDigest.unavailable(new View(Availability.NO_JIRA, null, List.of()))).contains("Jira")
                .contains("pas configuré");
        assertThat(SprintDigest.unavailable(new View(Availability.NOT_READ, null, List.of())))
                .contains("prochaine synchronisation");
        assertThat(SprintDigest.unavailable(new View(Availability.NO_AGILE, T, List.of()))).contains("ne gère pas");
        assertThat(SprintDigest.unavailable(new View(Availability.NO_BOARD, T, List.of()))).contains("tableau Scrum");
        assertThat(SprintDigest.unavailable(new View(Availability.AVAILABLE, T, List.of())))
                .isEqualTo("Aucun sprint n'est en cours pour ce projet.");
        assertThat(SprintDigest.unavailable(new View(Availability.AVAILABLE, T, List.of(new Group(SPRINT, List.of())))))
                .contains("Sprint 48").contains("aucun ticket");
    }

    @Test
    void unSprintAvecDesTicketsNEstPasIndisponible() {
        Item one = new Item(issue("SPR-1", "Relances", "À faire", "new", null), null, SprintRank.TO_IMPORT);
        assertThat(SprintDigest.unavailable(new View(Availability.AVAILABLE, T, List.of(new Group(SPRINT, List.of(one))))))
                .isNull();
    }
}
