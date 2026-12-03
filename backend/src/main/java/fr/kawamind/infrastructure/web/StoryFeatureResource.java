package fr.kawamind.infrastructure.web;

import fr.kawamind.application.feature.ChooseStoryFeature;
import fr.kawamind.application.feature.FeatureViews;
import fr.kawamind.application.feature.ResolveStoryFeature;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.feature.StoryFeature;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.util.UUID;

/**
 * Feature d'une story (029, contracts/rest-api.md) : la dernière résolution, relancée en arrière-plan
 * si elle date ; le choix d'une page, l'écart, le retour à l'automatique.
 */
@Path("/api/sessions/{id}/feature")
@Produces(MediaType.APPLICATION_JSON)
public class StoryFeatureResource {

    public record FeatureInput(String mode, String address, String pageId) {
    }

    @Inject
    ResolveStoryFeature resolve;

    @Inject
    ChooseStoryFeature choose;

    @Inject
    FeatureViews views;

    @GET
    public FeatureViews.View current(@PathParam("id") String id) {
        UUID session = Ids.parse(id);
        ResolveStoryFeature.Current c = resolve.current(null, session);
        return views.of(resolve.projectOf(null, session), c.feature(), c.refreshing());
    }

    @PUT
    @Consumes(MediaType.APPLICATION_JSON)
    public FeatureViews.View change(@PathParam("id") String id, FeatureInput input) {
        UUID session = Ids.parse(id);
        if (input == null || input.mode() == null) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Indiquez le mode : CHOSEN, EXCLUDED ou AUTO.");
        }
        StoryFeature changed = switch (input.mode()) {
            case "CHOSEN" -> choose.choose(null, session, input.address(), input.pageId());
            case "EXCLUDED" -> {
                requireNoPage(input);
                yield choose.exclude(null, session);
            }
            case "AUTO" -> {
                requireNoPage(input);
                yield choose.automatic(null, session);
            }
            default -> throw new DomainException(ErrorCode.VALIDATION_FAILED,
                    "Indiquez le mode : CHOSEN, EXCLUDED ou AUTO.");
        };
        return views.of(resolve.projectOf(null, session), changed, false);
    }

    private static void requireNoPage(FeatureInput input) {
        if ((input.address() != null && !input.address().isBlank())
                || (input.pageId() != null && !input.pageId().isBlank())) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Une page ne se donne qu'avec le mode CHOSEN.");
        }
    }
}
