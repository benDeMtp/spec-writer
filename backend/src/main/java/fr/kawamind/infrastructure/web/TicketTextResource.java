package fr.kawamind.infrastructure.web;

import fr.kawamind.application.jira.PushTicketText;
import fr.kawamind.application.jira.RefreshImportedText;
import fr.kawamind.application.jira.TicketTextEditing;
import fr.kawamind.application.session.SessionSnapshot;
import fr.kawamind.domain.port.SessionRepository;
import fr.kawamind.domain.session.Implementation;
import fr.kawamind.domain.jira.TicketTextEdit;
import fr.kawamind.domain.port.TextDiff;
import jakarta.inject.Inject;
import fr.kawamind.application.specification.AcceptTicketText;
import fr.kawamind.application.specification.TicketTextProposals;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Texte du ticket d'une story pas encore rédigée (037, contracts/rest-api.md) : lu, retouché à la
 * main, avec l'historique de ses retouches.
 */
@Path("/api/sessions/{id}/ticket-text")
@Produces(MediaType.APPLICATION_JSON)
public class TicketTextResource {

    public record EditView(Instant at, String origin, String unifiedDiff) {
    }

    public record TicketTextView(String text, String hash, String syncState, boolean editable, List<EditView> edits) {
    }

    public record EditInput(String text, String baseHash) {
    }

    public record PushInput(Boolean confirm, String conflictResolution) {
    }

    /** US1 : proposition de l'IA, relue par diff ; {@code stale} si le texte a changé depuis. */
    public record ProposalView(UUID id, String text, String unifiedDiff, String summary, boolean stale, String origin) {
    }

    @Inject
    TicketTextEditing editing;
    @Inject
    TextDiff diff;

    @Inject
    PushTicketText pushTicketText;
    @Inject
    RefreshImportedText refreshImportedText;
    @Inject
    SessionRepository sessions;
    @Inject
    TicketTextProposals proposals;
    @Inject
    AcceptTicketText acceptTicketText;

    /** 026 (R7) : reprise du texte du ticket depuis Jira, sans modèle (« Reprendre le texte Jira »). */
    @POST
    public SessionViews.SessionDetail refresh(@PathParam("id") String id) {
        UUID sessionId = Ids.parse(id);
        RefreshImportedText.Refreshed r = refreshImportedText.run(sessionId);
        return SessionViews.detail(new SessionSnapshot(r.session(), sessions.questionnaire(sessionId).orElseThrow(),
                List.of()), 0, r.ticket(), sessions.implementation(sessionId).orElseGet(Implementation::initial));
    }

    @GET
    @Path("/proposals/{pid}")
    public ProposalView proposal(@PathParam("id") String id, @PathParam("pid") String pid) {
        UUID sessionId = Ids.parse(id);
        TicketTextProposals.Proposal p = proposals.find(sessionId, Ids.parse(pid))
                .orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND,
                        "Cette proposition a expiré : demandez-en une nouvelle."));
        return new ProposalView(p.id(), p.text(), p.unifiedDiff(), p.summary(), p.stale(editing.current(sessionId).hash()),
                p.origin().name());
    }

    @POST
    @Path("/proposals/{pid}/accept")
    public TicketTextView accept(@PathParam("id") String id, @PathParam("pid") String pid) {
        UUID sessionId = Ids.parse(id);
        acceptTicketText.accept(sessionId, Ids.parse(pid));
        return view(sessionId);
    }

    @DELETE
    @Path("/proposals/{pid}")
    public Response discard(@PathParam("id") String id, @PathParam("pid") String pid) {
        proposals.discard(Ids.parse(id), Ids.parse(pid));
        return Response.noContent().build();
    }

    @GET
    public TicketTextView get(@PathParam("id") String id) {
        return view(Ids.parse(id));
    }

    @PUT
    @Consumes(MediaType.APPLICATION_JSON)
    public TicketTextView edit(@PathParam("id") String id, EditInput input) {
        UUID sessionId = Ids.parse(id);
        editing.edit(sessionId, input == null ? null : input.text(), input == null ? null : input.baseHash());
        return view(sessionId);
    }

    /** US2 : 200 et le texte après l'envoi ou la reprise de la version Jira ; 409 en cas de conflit. */
    @POST
    @Path("/push")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response push(@PathParam("id") String id, PushInput input) {
        UUID sessionId = Ids.parse(id);
        PushTicketText.Outcome outcome = pushTicketText.run(sessionId, input != null && Boolean.TRUE.equals(input.confirm()),
                JiraLinkResource.resolution(input == null ? null : input.conflictResolution()));
        return switch (outcome) {
            case PushTicketText.Conflict c -> Response.status(Response.Status.CONFLICT).type(Problem.MEDIA_TYPE)
                    .entity(JiraLinkResource.ConflictProblem.of(c)).build();
            case PushTicketText.Pushed p -> Response.ok(view(sessionId)).build();
            case PushTicketText.TakenFromJira t -> Response.ok(view(sessionId)).build();
        };
    }

    TicketTextView view(UUID sessionId) {
        TicketTextEditing.Current current = editing.current(sessionId);
        List<EditView> edits = editing.history(sessionId).stream().map(this::edit).toList();
        return new TicketTextView(current.text(), current.hash(), current.ticket().syncState().name(), current.editable(),
                edits);
    }

    private EditView edit(TicketTextEdit e) {
        return new EditView(e.at(), e.origin().name(), diff.unified(e.before(), e.after(), "Avant", "Après"));
    }
}
