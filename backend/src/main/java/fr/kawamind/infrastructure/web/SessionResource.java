package fr.kawamind.infrastructure.web;

import fr.kawamind.domain.session.StoryNature;
import fr.kawamind.application.project.MoveSession;
import fr.kawamind.application.session.AnswerQuestion;
import fr.kawamind.application.session.ChangeStatus;
import fr.kawamind.application.session.EvolveSpecification;
import fr.kawamind.application.session.ConcludeQuestionnaire;
import fr.kawamind.application.session.ManageSessions;
import fr.kawamind.application.session.SessionSnapshot;
import fr.kawamind.application.session.StartSession;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.jira.LinkedJiraTicket;
import fr.kawamind.domain.port.LinkedTicketRepository;
import fr.kawamind.domain.port.SessionRepository;
import fr.kawamind.domain.port.SpecificationRepository;
import fr.kawamind.domain.session.Implementation;
import fr.kawamind.domain.session.ImplementationStatus;
import fr.kawamind.domain.session.Session;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.util.List;
import java.util.UUID;

/** {@code /api/sessions} : besoin, questionnaire et conclusion (contracts/openapi.yaml, US2). */
@Path("/api/sessions")
@Produces(MediaType.APPLICATION_JSON)
public class SessionResource {

    /** {@code attachmentIds} : documents joints sur l'écran du besoin, dans l'ordre d'ajout (009). */
    /** {@code nature} : FUNCTIONAL (défaut) ou TECHNICAL (030). */
    public record CreateRequest(String need, String name, List<String> attachmentIds, String nature) {

        public CreateRequest(String need, String name, List<String> attachmentIds) {
            this(need, name, attachmentIds, null);
        }
    }

    public record AnswerRequest(String value, Boolean skip) {
    }

    public record RenameRequest(String name) {
    }

    public record MoveRequest(String projectId) {
    }

    public record NatureRequest(String nature) {
    }

    public record StatusRequest(String status, Boolean confirmUnlock) {
    }

    @Inject
    SessionRepository sessions;
    @Inject
    SpecificationRepository versions;
    @Inject
    LinkedTicketRepository tickets;
    @Inject
    fr.kawamind.domain.port.LostJiraLinks lostLinks;
    @Inject
    fr.kawamind.domain.port.TicketWatchRepository watches;
    @Inject
    StartSession startSession;

    @Inject
    fr.kawamind.application.session.ChangeStoryNature changeStoryNature;
    @Inject
    AnswerQuestion answerQuestion;
    @Inject
    ConcludeQuestionnaire concludeQuestionnaire;
    @Inject
    ManageSessions manageSessions;
    @Inject
    StorySummaries summaries;
    @Inject
    MoveSession moveSession;
    @Inject
    ChangeStatus changeStatus;
    @Inject
    fr.kawamind.application.session.ReconcileStoryStatuses statuses;
    @Inject
    fr.kawamind.domain.port.TrackerStatusRepository trackers;
    @Inject
    fr.kawamind.application.jira.JiraAccess jiraAccess;
    @Inject
    EvolveSpecification evolveSpecification;
    @Inject
    fr.kawamind.application.interview.PrepareInterview prepareInterview;
    @Inject
    fr.kawamind.application.jira.RefreshImportedText refreshImportedText;
    @Inject
    fr.kawamind.application.session.StartQuestioning startQuestioning;

    @GET
    public List<SessionViews.SessionSummary> list() {
        return summaries.all();
    }

    @PATCH
    @Path("/{id}")
    @Consumes(MediaType.APPLICATION_JSON)
    public SessionViews.SessionSummary rename(@PathParam("id") String id, RenameRequest request) {
        UUID sessionId = Ids.parse(id);
        Session renamed = manageSessions.rename(sessionId, request == null ? null : request.name());
        return SessionViews.summary(renamed, versions.lastNumber(sessionId), ticket(sessionId),
                implementation(sessionId).status());
    }

    /**
     * {@code discussions} : {@code delete} (par défaut) supprime les discussions rattachées,
     * {@code keep} les garde sans spécification (011, research.md R7).
     */
    @DELETE
    @Path("/{id}")
    public void delete(@PathParam("id") String id, @QueryParam("discussions") String discussions) {
        if (discussions != null && !"delete".equals(discussions) && !"keep".equals(discussions)) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "discussions : delete ou keep.");
        }
        manageSessions.delete(Ids.parse(id), "keep".equals(discussions));
    }

    public record DiscussionCount(int count) {
    }

    /** Discussions rattachées : la confirmation de suppression propose de les garder (011). */
    @GET
    @Path("/{id}/discussions/count")
    public DiscussionCount discussions(@PathParam("id") String id) {
        return new DiscussionCount(manageSessions.discussions(Ids.parse(id)));
    }

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    public Response create(CreateRequest request) {
        if (request == null) {
            throw new DomainException(ErrorCode.NEED_TOO_SHORT);
        }
        List<UUID> attachments = request.attachmentIds() == null ? List.of()
                : request.attachmentIds().stream().map(Ids::draft).toList();
        SessionSnapshot snapshot = startSession.run(request.need(), request.name(), attachments,
                nature(request.nature()));
        return Response.status(Response.Status.CREATED).entity(SessionViews.detail(snapshot, 0, null)).build();
    }

    @GET
    @Path("/{id}")
    public SessionViews.SessionDetail get(@PathParam("id") String id) {
        UUID sessionId = Ids.parse(id);
        Session session = sessions.find(sessionId).orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND));
        LinkedJiraTicket ticket = ticket(sessionId);
        int latest = versions.lastNumber(sessionId);
        // 026 (R7) : ticket d'une story non rédigée modifié dans Jira depuis l'import
        boolean changed = latest == 0 && refreshImportedText.changed(sessionId, ticket)
                // 035 : ticket surveillé modifié depuis le dernier échange
                || ticket != null && watches.find(sessionId).filter(w -> w.issueKey().equals(ticket.issueKey()))
                        .map(fr.kawamind.domain.jira.TicketWatch::pending).orElse(false);
        return SessionViews.detail(new SessionSnapshot(session, sessions.questionnaire(sessionId).orElseThrow(), List.of()),
                latest, ticket, implementation(sessionId), lostLinks.find(sessionId).orElse(null), changed)
                .withImplementation(SessionViews.ImplementationView.of(implementation(sessionId),
                        trackers.find(sessionId), false, jiraAccess.linked(session.projectId()), ticket != null));
    }

    @PUT
    @Path("/{id}/questions/{questionId}/answer")
    @Consumes(MediaType.APPLICATION_JSON)
    public SessionViews.SessionDetail answer(@PathParam("id") String id, @PathParam("questionId") String questionId,
            AnswerRequest request) {
        boolean skip = request != null && Boolean.TRUE.equals(request.skip());
        if (request == null || !skip && request.value() == null) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Saisissez une réponse, ou passez la question.");
        }
        UUID sessionId = Ids.parse(id);
        SessionSnapshot snapshot = answerQuestion.run(sessionId, Ids.parse(questionId), request.value(), skip);
        return SessionViews.detail(snapshot, versions.lastNumber(sessionId), ticket(sessionId), implementation(sessionId));
    }

    /** Statut d'implémentation (FR-026) ; quitter « implémentée » exige {@code confirmUnlock}. */
    @PUT
    @Path("/{id}/status")
    @Consumes(MediaType.APPLICATION_JSON)
    public SessionViews.ImplementationView status(@PathParam("id") String id, StatusRequest request) {
        if (request == null || request.status() == null) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Le statut est obligatoire.");
        }
        ImplementationStatus target;
        try {
            target = ImplementationStatus.valueOf(request.status());
        } catch (IllegalArgumentException e) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Statut inconnu.");
        }
        UUID sessionId = Ids.parse(id);
        return view(sessionId, changeStatus.run(sessionId, target, Boolean.TRUE.equals(request.confirmUnlock())));
    }

    /**
     * 033 : statut du ticket lié relu dans Jira et réconcilié ; Jira injoignable garde le dernier
     * statut connu ({@code tracker.stale}). Story non liée : vue inchangée.
     */
    @POST
    @Path("/{id}/status/refresh")
    public SessionViews.ImplementationView refreshStatus(@PathParam("id") String id) {
        UUID sessionId = Ids.parse(id);
        fr.kawamind.application.session.ReconcileStoryStatuses.Refreshed r = statuses.refresh(sessionId);
        return SessionViews.ImplementationView.of(r.implementation(), r.tracker(), r.stale(),
                jiraAccess.linked(jiraAccess.projectOf(sessionId)), ticket(sessionId) != null);
    }

    private SessionViews.ImplementationView view(UUID sessionId, Implementation implementation) {
        return SessionViews.ImplementationView.of(implementation, trackers.find(sessionId), false,
                jiraAccess.linked(jiraAccess.projectOf(sessionId)), ticket(sessionId) != null);
    }

    /** Évolution d'une spécification : nouvelle session en brouillon, dans le même projet (FR-026b). */
    @POST
    @Path("/{id}/evolutions")
    public Response evolve(@PathParam("id") String id) {
        SessionSnapshot evolved = evolveSpecification.run(Ids.parse(id));
        return Response.status(Response.Status.CREATED)
                .entity(SessionViews.detail(evolved, 0, null, implementation(evolved.session().id()))).build();
    }

    /** Déplace la spécification vers un autre projet, avec ses versions (FR-004 de 002). */
    @PUT
    @Path("/{id}/project")
    @Consumes(MediaType.APPLICATION_JSON)
    public void move(@PathParam("id") String id, MoveRequest request) {
        UUID projectId;
        try {
            projectId = Ids.parse(request == null ? null : request.projectId());
        } catch (DomainException e) {
            throw new DomainException(ErrorCode.PROJECT_NOT_FOUND);
        }
        moveSession.run(Ids.parse(id), projectId);
    }

    /** 030 (R11) : dit ou change la nature de la story ; les versions ne changent pas. */
    @PUT
    @Path("/{id}/nature")
    @Consumes(MediaType.APPLICATION_JSON)
    public SessionViews.SessionDetail changeNature(@PathParam("id") String id, NatureRequest request) {
        UUID sessionId = Ids.parse(id);
        StoryNature nature = nature(request == null ? null : request.nature());
        if (request == null || request.nature() == null) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "La nature est FUNCTIONAL ou TECHNICAL.");
        }
        Session session = changeStoryNature.run(sessionId, nature);
        int latest = versions.lastNumber(sessionId);
        return SessionViews.detail(new SessionSnapshot(session, sessions.questionnaire(sessionId).orElseThrow(), List.of()),
                latest, ticket(sessionId), implementation(sessionId));
    }

    /** Nature écrite par le front : absente, la story est fonctionnelle ; inconnue, refusée. */
    static StoryNature nature(String raw) {
        if (raw == null || raw.isBlank()) {
            return StoryNature.FUNCTIONAL;
        }
        try {
            return StoryNature.valueOf(raw.strip());
        } catch (IllegalArgumentException e) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "La nature est FUNCTIONAL ou TECHNICAL.");
        }
    }

    @POST
    @Path("/{id}/ticket-text")
    public SessionViews.SessionDetail refreshTicketText(@PathParam("id") String id) {
        UUID sessionId = Ids.parse(id);
        fr.kawamind.application.jira.RefreshImportedText.Refreshed r = refreshImportedText.run(sessionId);
        return SessionViews.detail(new SessionSnapshot(r.session(), sessions.questionnaire(sessionId).orElseThrow(),
                List.of()), 0, r.ticket(), implementation(sessionId));
    }

    /** 026 (US3) : premier lot de questions d'une story reprise telle quelle. */
    @POST
    @Path("/{id}/questioning")
    public SessionViews.SessionDetail startQuestioning(@PathParam("id") String id) {
        UUID sessionId = Ids.parse(id);
        return SessionViews.detail(startQuestioning.run(sessionId), versions.lastNumber(sessionId), ticket(sessionId),
                implementation(sessionId));
    }

    @POST
    @Path("/{id}/conclude")
    public SessionViews.SessionDetail conclude(@PathParam("id") String id) {
        UUID sessionId = Ids.parse(id);
        return SessionViews.detail(concludeQuestionnaire.run(sessionId), versions.lastNumber(sessionId), ticket(sessionId),
                implementation(sessionId));
    }

    private Implementation implementation(UUID sessionId) {
        return sessions.implementation(sessionId).orElseGet(Implementation::initial);
    }

    private LinkedJiraTicket ticket(UUID sessionId) {
        return tickets.findBySession(sessionId).orElse(null);
    }
}
