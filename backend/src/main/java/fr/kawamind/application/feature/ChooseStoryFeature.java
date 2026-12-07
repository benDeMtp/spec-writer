package fr.kawamind.application.feature;

import fr.kawamind.application.settings.ConfluenceAccess;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.feature.FeaturePageRef;
import fr.kawamind.domain.feature.StoryFeature;
import fr.kawamind.domain.port.ClockPort;
import fr.kawamind.domain.port.ConfluenceClient;
import fr.kawamind.domain.port.ConfluenceClient.ConfluenceException;
import fr.kawamind.domain.port.StoryFeatureRepository;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Correction de la feature d'une story par l'utilisateur (029, US3, R10) : choisir une page par son
 * adresse ou son identifiant, l'écarter, ou revenir à la feature retrouvée par l'Epic.
 */
public class ChooseStoryFeature {

    private static final Pattern ID = Pattern.compile("\\d{1,20}");
    private static final int MAX_ADDRESS = 2_000;

    private final ResolveStoryFeature resolve;
    private final ConfluenceAccess confluence;
    private final ConfluenceClient client;
    private final ReadFeaturePage pages;
    private final StoryFeatureRepository features;
    private final ClockPort clock;

    public ChooseStoryFeature(ResolveStoryFeature resolve, ConfluenceAccess confluence, ConfluenceClient client,
            ReadFeaturePage pages, StoryFeatureRepository features, ClockPort clock) {
        this.resolve = resolve;
        this.confluence = confluence;
        this.client = client;
        this.pages = pages;
        this.features = features;
        this.clock = clock;
    }

    /** Page choisie par son adresse ({@code address}) ou son identifiant ({@code pageId}), l'un des deux. */
    public StoryFeature choose(UUID projectId, UUID sessionId, String address, String pageId) {
        boolean byAddress = address != null && !address.isBlank();
        boolean byId = pageId != null && !pageId.isBlank();
        if (byAddress == byId) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Donnez l'adresse de la page ou son identifiant.");
        }
        UUID project = resolve.projectOf(projectId, sessionId);
        ConfluenceClient.Endpoint endpoint = confluence.endpoint()
                .orElseThrow(() -> new DomainException(ErrorCode.CONFLUENCE_NOT_CONFIGURED));
        String id;
        if (byId) {
            if (!ID.matcher(pageId.strip()).matches()) {
                throw new DomainException(ErrorCode.VALIDATION_FAILED, "Identifiant de page Confluence invalide.");
            }
            id = pageId.strip();
        } else {
            if (address.length() > MAX_ADDRESS) {
                throw new DomainException(ErrorCode.VALIDATION_FAILED, "Adresse trop longue.");
            }
            try {
                id = client.resolve(endpoint, address.strip());
            } catch (ConfluenceException e) {
                throw refused(e.failure());
            }
        }
        ReadFeaturePage.Outcome read = pages.read(project, id);
        switch (read.status()) {
            case UNREADABLE -> throw refused(ConfluenceClient.Failure.FORBIDDEN);
            case UNAVAILABLE -> throw refused(ConfluenceClient.Failure.UNREACHABLE);
            case NOT_CONFIGURED -> throw new DomainException(ErrorCode.CONFLUENCE_NOT_CONFIGURED);
            default -> {
                // page lue
            }
        }
        StoryFeature chosen = StoryFeature.chosen(sessionId, new FeaturePageRef(id, read.page().title()), clock.now());
        features.save(chosen);
        return chosen;
    }

    /** Feature écartée : rien n'est transmis, jusqu'au retour à l'automatique (FR-009). */
    public StoryFeature exclude(UUID projectId, UUID sessionId) {
        resolve.projectOf(projectId, sessionId);
        StoryFeature excluded = StoryFeature.excluded(sessionId, clock.now());
        features.save(excluded);
        return excluded;
    }

    /** Retour à la feature retrouvée par l'Epic. */
    public StoryFeature automatic(UUID projectId, UUID sessionId) {
        return resolve.automatic(projectId, sessionId);
    }

    /** Refus d'une adresse, avec le texte de l'ajout d'une racine Confluence (016). */
    static DomainException refused(ConfluenceClient.Failure failure) {
        String code;
        String text;
        switch (failure) {
            case OTHER_HOST -> {
                code = "OTHER_HOST";
                text = "Cette page n'est pas sur le serveur Confluence déclaré dans Configuration.";
            }
            case NOT_A_PAGE, NOT_FOUND, NOT_CONFLUENCE, REJECTED -> {
                code = "NOT_A_PAGE";
                text = "Cette adresse ne désigne pas une page Confluence lisible. Copiez l'adresse de la page depuis"
                        + " votre navigateur.";
            }
            case UNAUTHORIZED, FORBIDDEN -> {
                code = "ACCESS_DENIED";
                text = "Votre jeton ne donne pas accès à cette page.";
            }
            default -> {
                code = "UNREACHABLE";
                text = "Confluence ne répond pas. Vérifiez votre connexion, puis réessayez.";
            }
        }
        return new DomainException(ErrorCode.VALIDATION_FAILED, text + " (" + code + ")");
    }
}
