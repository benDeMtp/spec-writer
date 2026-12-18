package fr.kawamind.infrastructure.web;

import fr.kawamind.application.interview.PrepareInterview;
import fr.kawamind.application.jira.RefreshImportedText;
import fr.kawamind.application.session.ManageSessions;
import fr.kawamind.domain.jira.LinkedJiraTicket;
import fr.kawamind.domain.port.LinkedTicketRepository;
import fr.kawamind.domain.port.LostJiraLinks;
import fr.kawamind.domain.port.ProjectSprints;
import fr.kawamind.domain.session.StoryProgress;
import fr.kawamind.domain.session.StoryProgress.NextAction;
import fr.kawamind.domain.session.StoryProgress.StoryStage;
import fr.kawamind.domain.sprint.SprintRef;
import fr.kawamind.domain.sprint.SprintSnapshot;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Résumés des stories du projet courant (027) : étape et action suivante de chacune. Partagés par la
 * liste des stories et la rubrique « Sprint en cours » de l'accueil (031), pour un seul calcul.
 */
@ApplicationScoped
public class StorySummaries {

    @Inject
    LinkedTicketRepository tickets;
    @Inject
    LostJiraLinks lostLinks;
    @Inject
    ManageSessions manageSessions;
    @Inject
    PrepareInterview prepareInterview;
    @Inject
    RefreshImportedText refreshImportedText;
    @Inject
    ProjectSprints sprints;
    @Inject
    fr.kawamind.domain.port.TicketWatchRepository watches;

    public List<SessionViews.SessionSummary> all() {
        Map<UUID, LinkedJiraTicket> linked = tickets.all().stream()
                .collect(Collectors.toMap(LinkedJiraTicket::sessionId, Function.identity()));
        Set<UUID> lost = lostLinks.sessions();
        // 035 (R8) : changement surveillé en attente, quelle que soit la story liée
        Set<UUID> watched = watches.all().stream().filter(fr.kawamind.domain.jira.TicketWatch::pending)
                .map(fr.kawamind.domain.jira.TicketWatch::sessionId).collect(Collectors.toSet());
        Map<UUID, SprintSnapshot> bySprint = new HashMap<>();
        // 027 : la liste est déjà triée par dernière activité ; le ticket modifié n'est lu que pour une
        // story liée sans version (026), la seule à le signaler avant la poussée
        return manageSessions.list().stream().map(e -> {
            UUID id = e.session().id();
            LinkedJiraTicket ticket = linked.get(id);
            boolean changed = ticket != null && (watched.contains(id)
                    || e.latestVersion() == 0 && refreshImportedText.changed(id, ticket));
            SessionViews.SessionSummary summary = SessionViews.summary(e, ticket, e.session().readable()
                    && e.latestVersion() > 0 ? prepareInterview.pending(id).orElse(null) : null, changed,
                    lost.contains(id));
            // 031 (R7) : un état des sprints par projet, lu une fois
            SprintSnapshot snapshot = ticket == null ? null : bySprint.computeIfAbsent(e.session().projectId(),
                    p -> sprints.current(p).orElse(null));
            return snapshot == null ? summary
                    : summary.withSprint(snapshot.sprintOf(ticket.issueKey()).map(SprintRef::of).orElse(null));
        }).toList();
    }

    /** Où en est chaque story, par identifiant. */
    public Map<UUID, StoryProgress> progress() {
        return all().stream().collect(Collectors.toMap(SessionViews.SessionSummary::id,
                s -> new StoryProgress(StoryStage.valueOf(s.stage()), NextAction.valueOf(s.nextAction()))));
    }
}
