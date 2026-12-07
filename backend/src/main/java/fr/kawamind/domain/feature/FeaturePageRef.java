package fr.kawamind.domain.feature;

import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import java.util.regex.Pattern;

/** Page Confluence candidate ou retenue comme feature : identifiant numérique et titre (029). */
public record FeaturePageRef(String pageId, String title) {

    public static final int MAX_TITLE = 255;
    private static final Pattern ID = Pattern.compile("\\d{1,20}");

    public FeaturePageRef {
        if (pageId == null || !ID.matcher(pageId).matches()) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Identifiant de page Confluence invalide.");
        }
        title = StoryFeature.bounded(title == null || title.isBlank() ? "Page " + pageId : title.strip());
    }
}
