package fr.kawamind.infrastructure.web;

import fr.kawamind.application.jira.CreateJiraTicket;
import fr.kawamind.application.jira.PreviewJiraTicket;
import fr.kawamind.application.jira.PushToJira;
import fr.kawamind.application.jira.RetryRelatedLink;
import fr.kawamind.domain.port.LinkedTicketRepository;
import fr.kawamind.domain.port.SessionRelationRepository;
import fr.kawamind.domain.session.SessionRelation;
import java.util.UUID;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorAction;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.jira.ConflictResolution;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * {@code /api/sessions/{id}/jira} : création du ticket (FR-036 à FR-038) et envoi de la description vers
 * le ticket lié (FR-047, FR-048), toujours après aperçu et confirmation.
 */
@Path("/api/sessions/{id}/jira")
@Produces(MediaType.APPLICATION_JSON)
public class JiraLinkResource {

    public record PushRequest(Boolean confirm, Integer versionNumber, String conflictResolution) {
    }

    /** 409 : erreur au format Problem, avec les deux versions à départager. */
    public record ConflictProblem(String type, String title, int status, String code, String userMessage,
            ErrorAction action, String jiraDescriptionMarkdown, String localMarkdown, Instant jiraUpdated,
            String jiraDiff, boolean referenceKnown) {

        static ConflictProblem of(PushToJira.Conflict c) {
            Problem p = Problem.of(ErrorCode.JIRA_CONFLICT);
            return new ConflictProblem(p.type(), p.title(), p.status(), p.code(), p.userMessage(), p.action(),
                    c.jiraDescriptionMarkdown(), c.localMarkdown(), c.jiraUpdated(), c.jiraDiff(), c.referenceKnown());
        }

        /** 037 : conflit à l'envoi du texte retouché d'un ticket. */
        static ConflictProblem of(fr.kawamind.application.jira.PushTicketText.Conflict c) {
            Problem p = Problem.of(ErrorCode.JIRA_CONFLICT);
            return new ConflictProblem(p.type(), p.title(), p.status(), p.code(), p.userMessage(), p.action(),
                    c.jiraDescriptionMarkdown(), c.localMarkdown(), c.jiraUpdated(), c.jiraDiff(), c.referenceKnown());
        }
    }

    public record PreviewRequest(Integer versionNumber, String issueTypeId) {
    }

    /** {@code extraFields} : valeurs saisies pour les champs obligatoires du projet (FR-036b). */
    public record CreateRequest(Boolean confirm, Integer versionNumber, String issueTypeId, Map<String, Object> extraFields) {
    }

    @Inject
    PushToJira pushToJira;
    @Inject
    PreviewJiraTicket previewJiraTicket;
    @Inject
    CreateJiraTicket createJiraTicket;
    @Inject
    RetryRelatedLink retryRelatedLink;
    @Inject
    SessionRelationRepository relations;
    @Inject
    LinkedTicketRepository tickets;

    /** 201 et le ticket lié ; 409 si la session est déjà liée ; 502 si Jira refuse, avec la cause. */
    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    public Response create(@PathParam("id") String id, CreateRequest request) {
        if (request == null || request.versionNumber() == null) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Indiquez la version à envoyer.");
        }
        Map<String, String> extra = new HashMap<>();
        if (request.extraFields() != null) {
            request.extraFields().forEach((field, value) -> extra.put(field, value == null ? null : String.valueOf(value)));
        }
        UUID sessionId = Ids.parse(id);
        CreateJiraTicket.Created created = createJiraTicket.create(sessionId, request.versionNumber(),
                Boolean.TRUE.equals(request.confirm()), request.issueTypeId(), extra);
        return Response.status(Response.Status.CREATED).entity(SessionViews.ticket(created.ticket(),
                relations.find(sessionId).orElse(null), created.labelWarning())).build();
    }

    /** Réessaie le lien « relates to » de la story créée vers le ticket fermé (FR-035 de 002). */
    @POST
    @Path("/relation/retry")
    public SessionViews.LinkedTicketView retryRelation(@PathParam("id") String id) {
        UUID sessionId = Ids.parse(id);
        SessionRelation relation = retryRelatedLink.run(sessionId);
        return SessionViews.ticket(tickets.findBySession(sessionId).orElse(null), relation);
    }

    /** Ce que Jira recevra ; rien n'est envoyé. */
    @POST
    @Path("/preview")
    @Consumes(MediaType.APPLICATION_JSON)
    public PreviewJiraTicket.Preview preview(@PathParam("id") String id, PreviewRequest request) {
        if (request == null || request.versionNumber() == null) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Indiquez la version à envoyer.");
        }
        return previewJiraTicket.run(Ids.parse(id), request.versionNumber(), request.issueTypeId());
    }

    /**
     * 200 et le ticket lié après un envoi, une reprise de la version Jira ou {@code INTEGRATE} ; 409 en
     * cas de conflit, avec le diff Jira depuis la référence (035).
     */
    @PUT
    @Consumes(MediaType.APPLICATION_JSON)
    public Response push(@PathParam("id") String id, PushRequest request) {
        if (request == null || request.versionNumber() == null) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Indiquez la version à envoyer.");
        }
        PushToJira.Outcome outcome = pushToJira.run(Ids.parse(id), request.versionNumber(),
                Boolean.TRUE.equals(request.confirm()), resolution(request.conflictResolution()));
        return switch (outcome) {
            case PushToJira.Pushed p -> Response.ok(SessionViews.ticket(p.ticket())).build();
            case PushToJira.TakenFromJira t -> Response.ok(SessionViews.ticket(t.ticket())).build();
            case PushToJira.Integrated i -> Response.ok(SessionViews.ticket(i.ticket())).build();
            case PushToJira.Conflict c -> Response.status(Response.Status.CONFLICT).type(Problem.MEDIA_TYPE)
                    .entity(ConflictProblem.of(c)).build();
        };
    }

    static ConflictResolution resolution(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return Arrays.stream(ConflictResolution.values()).filter(r -> r.name().equals(value)).findFirst()
                .orElseThrow(() -> new DomainException(ErrorCode.VALIDATION_FAILED,
                        "Choix inconnu : OVERWRITE, TAKE_JIRA ou INTEGRATE."));
    }
}
