package fr.kawamind.infrastructure.jira;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import java.util.Map;

/** API Agile de Jira Software Server / Data Center (031, research R1) : tableaux et sprints. */
@Path("/rest/agile/1.0")
@Produces(MediaType.APPLICATION_JSON)
public interface JiraAgileApi extends AutoCloseable {

    @GET
    @Path("/board")
    Map<String, Object> boards(@QueryParam("projectKeyOrId") String project, @QueryParam("type") String type,
            @QueryParam("startAt") int startAt, @QueryParam("maxResults") int maxResults);

    @GET
    @Path("/board/{board}/sprint")
    Map<String, Object> sprints(@PathParam("board") long board, @QueryParam("state") String state,
            @QueryParam("startAt") int startAt, @QueryParam("maxResults") int maxResults);

    @GET
    @Path("/board/{board}/sprint/{sprint}/issue")
    Map<String, Object> sprintIssues(@PathParam("board") long board, @PathParam("sprint") long sprint,
            @QueryParam("jql") String jql, @QueryParam("fields") String fields, @QueryParam("startAt") int startAt,
            @QueryParam("maxResults") int maxResults);

    @Override
    void close();
}
