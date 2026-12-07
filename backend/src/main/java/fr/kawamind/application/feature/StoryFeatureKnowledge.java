package fr.kawamind.application.feature;

import fr.kawamind.domain.exploration.ExplorationRequest;
import fr.kawamind.domain.feature.FeaturePage;
import fr.kawamind.domain.feature.StoryFeature;
import fr.kawamind.domain.knowledge.Provenance;
import fr.kawamind.domain.knowledge.SourceOrigin;
import fr.kawamind.domain.port.ClockPort;
import fr.kawamind.domain.port.ConfluenceClient;
import fr.kawamind.domain.port.FeaturePageRepository;
import fr.kawamind.domain.port.ReliabilityRepository;
import fr.kawamind.domain.port.StoryFeatureRepository;
import java.util.Optional;
import java.util.UUID;

/**
 * Feature d'une story pour la rédaction et la conversation (029, R6, R8) : la version de la page est
 * vérifiée avant usage ; supprimée ou protégée, la feature passe illisible et n'est plus transmise.
 */
public class StoryFeatureKnowledge implements StoryFeatures {

    private final StoryFeatureRepository features;
    private final ReadFeaturePage pages;
    private final ReliabilityRepository reliability;
    private final ClockPort clock;
    private final FeaturePageRepository read;

    public StoryFeatureKnowledge(StoryFeatureRepository features, ReadFeaturePage pages, ReliabilityRepository reliability,
            ClockPort clock, FeaturePageRepository read) {
        this.features = features;
        this.pages = pages;
        this.reliability = reliability;
        this.clock = clock;
        this.read = read;
    }

    /**
     * Page de feature déjà lue, entière, pour l'outil d'exploration de l'agent (029, R9) : seule une
     * page lue comme feature d'une story du projet est servie, jamais une adresse quelconque.
     */
    public Optional<ExplorationRequest> whole(UUID projectId, String ref) {
        if (projectId == null || ref == null) {
            return Optional.empty();
        }
        return ConfluenceClient.pageId(ref).flatMap(id -> read.find(projectId, id))
                .filter(p -> pages.ref(p.pageId()).map(ref::equals).orElse(false))
                .map(p -> new ExplorationRequest(ref, p.title(), ExplorationRequest.Kind.FOUND, p.fullText(),
                        new Provenance(SourceOrigin.FEATURE, p.updatedAt(),
                                reliability.find(projectId).level(SourceOrigin.FEATURE)),
                        0, true));
    }

    @Override
    public Optional<FeatureText> forStory(UUID projectId, UUID sessionId, int room) {
        if (projectId == null || sessionId == null || room <= 0) {
            return Optional.empty();
        }
        Optional<StoryFeature> kept = features.find(sessionId).filter(StoryFeature::transmissible);
        if (kept.isEmpty()) {
            return Optional.empty();
        }
        StoryFeature feature = kept.get();
        ReadFeaturePage.Outcome read = pages.read(projectId, feature.page().pageId());
        if (read.status() == ReadFeaturePage.Status.UNREADABLE) {
            features.save(feature.unreadable(clock.now()));
            return Optional.empty();
        }
        if (read.page() == null) {
            return Optional.empty();
        }
        FeaturePage page = read.page();
        FeaturePage.Cut cut = page.text(room);
        String ref = pages.ref(page.pageId()).orElse("confluence:" + page.pageId());
        Provenance provenance = new Provenance(SourceOrigin.FEATURE, page.updatedAt(),
                reliability.find(projectId).level(SourceOrigin.FEATURE));
        return Optional.of(new FeatureText(ref, page.title(), cut.text(), cut.truncated(), page.fullText(), provenance,
                read.verified()));
    }
}
