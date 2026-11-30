package fr.kawamind.infrastructure.web;

import fr.kawamind.application.exploration.ManageExplorationModel;
import fr.kawamind.application.exploration.QualifyModel;
import fr.kawamind.domain.exploration.Qualification;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.util.List;

/**
 * Modèle d'exploration des documents et qualification locale (025, contracts/rest-api.md). Les
 * écritures passent par le contrôle d'origine de {@code LocalSecurityFilter}.
 */
@Path("/api/settings/exploration")
@Produces(MediaType.APPLICATION_JSON)
public class ExplorationSettingsResource {

    public record ModelRequest(String model) {
    }

    public record QualifyRequest(String model, boolean confirmed) {
    }

    /** Résultat d'une qualification : mesures, faits manqués (identifiants), verdict. */
    public record ResultView(String verdict, double recall, double fidelity, double anchors, int inventions,
            List<String> missed) {
    }

    public record ProgressView(String model, int requests, int done, String state, ResultView result, String reason) {
    }

    @Inject
    ManageExplorationModel manage;
    @Inject
    QualifyModel qualify;

    @GET
    public ManageExplorationModel.View view() {
        return manage.view();
    }

    @PUT
    @Path("/model")
    @Consumes(MediaType.APPLICATION_JSON)
    public ManageExplorationModel.View choose(ModelRequest request) {
        return manage.choose(request == null ? null : request.model());
    }

    @POST
    @Path("/qualifications")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response start(QualifyRequest request) {
        QualifyModel.Progress p = qualify.start(request == null ? null : request.model(),
                request != null && request.confirmed());
        return Response.accepted(view(p)).build();
    }

    @GET
    @Path("/qualifications/current")
    public Response current() {
        return qualify.current().map(p -> Response.ok(view(p)).build()).orElseGet(() -> Response.noContent().build());
    }

    private ProgressView view(QualifyModel.Progress p) {
        Qualification q = p.result();
        ResultView result = q == null ? null : new ResultView(q.verdict(q.fingerprint()).name(), q.recall(),
                q.fidelity(), q.anchors(), q.inventions(), q.missed());
        return new ProgressView(p.model(), p.requests(), p.done(), p.state().name(), result, p.reason());
    }
}
