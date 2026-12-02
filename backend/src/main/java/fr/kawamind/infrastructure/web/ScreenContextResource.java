package fr.kawamind.infrastructure.web;

import fr.kawamind.application.conversation.ResolveScreenContext;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

/**
 * Libellé de ce que montre un écran (028, FR-007) : ce que le panneau de l'agent affiche avant
 * l'envoi, calculé comme pour le message. Lecture locale seule, ni modèle ni Jira.
 */
@Path("/api/projects/{id}/screen-context")
@Produces(MediaType.APPLICATION_JSON)
public class ScreenContextResource {

    /** {@code ref} : forme gardée avec le message ({@code <session>}, {@code <session>@v<n>}, {@code <clé>}). */
    public record LabelView(String kind, String ref, String label, boolean outOfScope) {
    }

    @Inject
    ResolveScreenContext resolve;

    @GET
    public LabelView label(@PathParam("id") String id, @QueryParam("kind") String kind,
            @QueryParam("sessionId") String sessionId, @QueryParam("version") Integer version,
            @QueryParam("key") String key) {
        ResolveScreenContext.Label l = resolve.label(Ids.parse(id),
                new ConversationResource.ContextInput(kind, sessionId, version, key).toRef());
        return new LabelView(l.ref().kind().name(), l.ref().ref(), l.label(), l.outOfScope());
    }
}
