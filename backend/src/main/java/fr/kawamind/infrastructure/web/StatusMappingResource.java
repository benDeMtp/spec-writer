package fr.kawamind.infrastructure.web;

import fr.kawamind.application.session.ManageStatusMapping;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.util.List;

/** {@code /api/projects/{id}/status-mapping} : statuts de la story dans Jira (033, contracts/api.md). */
@Path("/api/projects/{id}/status-mapping")
@Produces(MediaType.APPLICATION_JSON)
public class StatusMappingResource {

    public record Input(List<String> ready, List<String> inProgress, List<String> implemented) {
    }

    @Inject
    ManageStatusMapping mappings;

    @GET
    public ManageStatusMapping.View get(@PathParam("id") String id) {
        return mappings.view(ProjectResource.projectId(id));
    }

    @PUT
    @Consumes(MediaType.APPLICATION_JSON)
    public ManageStatusMapping.View set(@PathParam("id") String id, Input input) {
        if (input == null) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED);
        }
        return mappings.save(ProjectResource.projectId(id), orEmpty(input.ready()), orEmpty(input.inProgress()),
                orEmpty(input.implemented()));
    }

    @DELETE
    public void remove(@PathParam("id") String id) {
        mappings.remove(ProjectResource.projectId(id));
    }

    private static List<String> orEmpty(List<String> names) {
        return names == null ? List.of() : names;
    }
}
