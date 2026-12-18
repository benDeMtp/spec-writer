package fr.kawamind.infrastructure.web;

import fr.kawamind.application.jira.PushToJira;
import fr.kawamind.application.jira.WatchTickets;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * {@code /api/sessions/{id}/ticket-change} (035, contracts/rest-api.md) : ticket lié modifié dans Jira
 * depuis le dernier échange, relu à la demande, intégré par l'utilisateur ou repris.
 */
@Path("/api/sessions/{id}/ticket-change")
@Produces(MediaType.APPLICATION_JSON)
public class TicketChangeResource {

    /** Version créée par la reprise et lien mis à jour. */
    public record Taken(int version, SessionViews.LinkedTicketView ticket) {
    }

    @Inject
    WatchTickets watchTickets;
    @Inject
    PushToJira pushToJira;

    /** Dernier état connu, sans appel à Jira. */
    @GET
    public WatchTickets.View get(@PathParam("id") String id) {
        return watchTickets.view(Ids.parse(id));
    }

    /** Relit le ticket tout de suite (FR-003) ; 503 si Jira ne répond pas. */
    @POST
    @Path("/check")
    public WatchTickets.View check(@PathParam("id") String id) {
        return watchTickets.check(Ids.parse(id));
    }

    /** « Je les intègre moi-même » : la référence avance, Jira n'est pas modifié. */
    @POST
    @Path("/integrate")
    public WatchTickets.View integrate(@PathParam("id") String id) {
        return watchTickets.integrate(Ids.parse(id));
    }

    /** « Reprendre la version Jira » d'une story rédigée : nouvelle version structurée. */
    @POST
    @Path("/take")
    public Response take(@PathParam("id") String id) {
        PushToJira.TakenFromJira taken = pushToJira.takeJira(Ids.parse(id));
        return Response.status(Response.Status.CREATED)
                .entity(new Taken(taken.version().number(), SessionViews.ticket(taken.ticket()))).build();
    }
}
