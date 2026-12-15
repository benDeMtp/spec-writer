package fr.kawamind.application.sprint;

import fr.kawamind.application.sprint.CurrentSprint.Item;
import fr.kawamind.application.sprint.CurrentSprint.View;
import fr.kawamind.domain.session.StoryProgress;
import fr.kawamind.domain.session.StoryProgress.NextAction;
import fr.kawamind.domain.session.StoryProgress.StoryStage;
import fr.kawamind.domain.sprint.Sprint;
import fr.kawamind.domain.sprint.SprintRank;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

/**
 * Le sprint en cours tel que l'agent le lit (031, US3, research R10) : un texte par ticket, avec les
 * mots de l'écran ({@code story-progress.ts}), et le motif d'une absence de sprint.
 */
public final class SprintDigest {

    private static final DateTimeFormatter END = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH);
    private static final Map<StoryStage, String> STAGES = new EnumMap<>(StoryStage.class);
    private static final Map<NextAction, String> ACTIONS = new EnumMap<>(NextAction.class);

    static {
        STAGES.put(StoryStage.DAMAGED, "Sauvegarde endommagée");
        STAGES.put(StoryStage.DONE, "Terminée");
        STAGES.put(StoryStage.JIRA_LINK_LOST, "Ticket supprimé dans Jira");
        STAGES.put(StoryStage.TICKET_CHANGED, "Ticket modifié dans Jira");
        STAGES.put(StoryStage.QUESTIONING, "En questionnaire");
        STAGES.put(StoryStage.NOT_WRITTEN, "Pas encore rédigée");
        STAGES.put(StoryStage.READY_TO_GENERATE, "Prête à générer");
        STAGES.put(StoryStage.JIRA_CONFLICT, "Écart avec Jira");
        STAGES.put(StoryStage.CHANGES_TO_SEND, "Modifications à envoyer");
        STAGES.put(StoryStage.IN_PROGRESS, "En cours d'implémentation");
        STAGES.put(StoryStage.READY_TO_IMPLEMENT, "Prête à implémenter");
        STAGES.put(StoryStage.WRITTEN, "Rédigée");
        ACTIONS.put(NextAction.OPEN, "Ouvrir");
        ACTIONS.put(NextAction.REFRESH_TICKET, "Reprendre le texte du ticket");
        ACTIONS.put(NextAction.ANSWER, "Répondre aux questions");
        ACTIONS.put(NextAction.WRITE, "Rédiger la spécification");
        ACTIONS.put(NextAction.GENERATE, "Générer la spécification");
        ACTIONS.put(NextAction.RESOLVE_CONFLICT, "Résoudre l'écart avec Jira");
        ACTIONS.put(NextAction.SEND_TO_JIRA, "Envoyer vers Jira");
        ACTIONS.put(NextAction.FOLLOW_TASKS, "Suivre les tâches");
        ACTIONS.put(NextAction.REVIEW, "Relire la spécification");
    }

    private SprintDigest() {
    }

    /** Titre de la source : « Sprint 48 · SPR-1 · titre ». */
    public static String title(Sprint sprint, Item item) {
        return sprint.name() + " · " + item.issue().key() + " · " + item.issue().title();
    }

    /** Ce que l'agent sait du ticket : sprint et fin, statut Jira, étape et action suivante de la story. */
    public static String text(Sprint sprint, Item item) {
        StringBuilder out = new StringBuilder("Dans le sprint en cours « ").append(sprint.name()).append(" »");
        if (sprint.endAt() != null) {
            out.append(", fin le ").append(END.format(sprint.endAt().atZone(ZoneId.systemDefault())));
        }
        out.append(". Statut Jira : ").append(item.issue().status() == null ? "inconnu" : item.issue().status());
        if (item.rank() == SprintRank.DONE) {
            out.append(" (terminé dans Jira)");
        }
        out.append(". ");
        StoryProgress progress = item.progress();
        if (item.issue().sessionId() == null) {
            out.append("Ticket repris par aucune story : à importer dans spec-writer.");
        } else if (progress == null) {
            out.append("Ticket repris par une story liée de spec-writer.");
        } else {
            out.append("Story de spec-writer, étape : ").append(STAGES.get(progress.stage()));
            String action = ACTIONS.get(progress.nextAction());
            if (action != null) {
                out.append(" ; action suivante : ").append(action);
            }
            out.append('.');
        }
        return out.toString();
    }

    /** Pourquoi le sprint n'a aucun ticket à donner ; nul s'il en a. */
    public static String unavailable(View view) {
        return switch (view.outcome()) {
            case NO_JIRA -> "Jira n'est pas configuré pour ce projet : le sprint en cours n'est pas connu.";
            case NOT_READ -> "Les sprints n'ont pas encore été lus : ils le seront à la prochaine synchronisation "
                    + "Jira du projet.";
            case NO_AGILE -> "Le Jira du projet ne gère pas les sprints (pas de Jira Software).";
            case NO_BOARD -> "Le projet n'a pas de tableau Scrum dans Jira : il n'a pas de sprint.";
            case AVAILABLE -> available(view);
        };
    }

    private static String available(View view) {
        if (view.sprints().isEmpty()) {
            return "Aucun sprint n'est en cours pour ce projet.";
        }
        if (view.sprints().stream().allMatch(g -> g.items().isEmpty())) {
            return "Le sprint en cours (" + String.join(", ", view.sprints().stream().map(g -> g.sprint().name())
                    .toList()) + ") ne compte aucun ticket du projet dans le périmètre de spec-writer.";
        }
        return null;
    }
}
