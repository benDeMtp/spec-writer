package fr.kawamind.infrastructure.web;

import fr.kawamind.application.sprint.CurrentSprint;
import fr.kawamind.domain.session.StoryProgress;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** {@code /api/projects/{id}/sprint} : rubrique « Sprint en cours » de l'accueil (031, US1). */
@Path("/api/projects/{id}/sprint")
@Produces(MediaType.APPLICATION_JSON)
public class SprintResource {

    /** Action d'un ticket du sprint qu'aucune story ne reprend. */
    static final String IMPORT = "IMPORT";

    record ItemView(String key, String title, String status, String statusCategory, UUID sessionId, String rank,
            String step, String nextAction) {
    }

    record SprintView(long id, String name, Instant startAt, Instant endAt, List<ItemView> items) {
    }

    record CurrentSprintView(String outcome, Instant readAt, List<SprintView> sprints) {
    }

    @Inject
    CurrentSprint currentSprint;
    @Inject
    StorySummaries summaries;

    @GET
    public CurrentSprintView current(@PathParam("id") UUID projectId) {
        Map<UUID, StoryProgress> progress = summaries.progress();
        CurrentSprint.View view = currentSprint.run(projectId, progress::get);
        return new CurrentSprintView(view.outcome().name(), view.readAt(), view.sprints().stream()
                .map(g -> new SprintView(g.sprint().id(), g.sprint().name(), g.sprint().startAt(), g.sprint().endAt(),
                        g.items().stream().map(SprintResource::item).toList()))
                .toList());
    }

    private static ItemView item(CurrentSprint.Item i) {
        StoryProgress p = i.progress();
        return new ItemView(i.issue().key(), i.issue().title(), i.issue().status(), i.issue().statusCategory(),
                i.issue().sessionId(), i.rank().name(), p == null ? null : p.stage().name(),
                p == null ? (i.issue().sessionId() == null ? IMPORT : null) : p.nextAction().name());
    }
}
