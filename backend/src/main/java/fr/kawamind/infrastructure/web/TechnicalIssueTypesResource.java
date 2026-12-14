package fr.kawamind.infrastructure.web;

import fr.kawamind.application.project.ManageTechnicalIssueTypes;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.util.List;

/** {@code /api/projects/{id}/technical-issue-types} : types Jira importés comme stories techniques (030). */
@Path("/api/projects/{id}/technical-issue-types")
@Produces(MediaType.APPLICATION_JSON)
public class TechnicalIssueTypesResource {

    public record Input(List<String> issueTypes) {
    }

    @Inject
    ManageTechnicalIssueTypes types;

    @GET
    public ManageTechnicalIssueTypes.View get(@PathParam("id") String id) {
        return types.view(ProjectResource.projectId(id));
    }

    @PUT
    @Consumes(MediaType.APPLICATION_JSON)
    public ManageTechnicalIssueTypes.View set(@PathParam("id") String id, Input input) {
        if (input == null || input.issueTypes() == null) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED);
        }
        return types.save(ProjectResource.projectId(id), input.issueTypes());
    }
}
