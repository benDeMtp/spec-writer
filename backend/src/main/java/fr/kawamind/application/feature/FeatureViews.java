package fr.kawamind.application.feature;

import fr.kawamind.application.jira.JiraAccess;
import fr.kawamind.domain.feature.FeaturePage;
import fr.kawamind.domain.feature.StoryFeature;
import fr.kawamind.domain.knowledge.Reliability;
import fr.kawamind.domain.knowledge.SourceOrigin;
import fr.kawamind.domain.port.FeaturePageRepository;
import fr.kawamind.domain.port.ReliabilityRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Vue de la feature d'une story (029, contracts/rest-api.md) : liens, version lue, fiabilité. */
public class FeatureViews {

    public record EpicView(String key, String summary, String url) {
    }

    public record PageView(String id, String title, String url, Integer version, Instant updatedAt,
            boolean verified) {
    }

    public record CandidateView(String id, String title, String url) {
    }

    public record View(String mode, String state, String reason, EpicView epic, PageView page,
            List<CandidateView> candidates, Reliability level, Instant checkedAt, boolean refreshing) {
    }

    private final JiraAccess jira;
    private final ReadFeaturePage pages;
    private final FeaturePageRepository read;
    private final ReliabilityRepository reliability;

    public FeatureViews(JiraAccess jira, ReadFeaturePage pages, FeaturePageRepository read,
            ReliabilityRepository reliability) {
        this.jira = jira;
        this.pages = pages;
        this.read = read;
        this.reliability = reliability;
    }

    public View of(UUID projectId, StoryFeature f, boolean refreshing) {
        EpicView epic = f.epicKey() == null ? null
                : new EpicView(f.epicKey(), f.epicSummary(),
                        jira.target().map(t -> t.issueUrl(f.epicKey())).orElse(null));
        PageView page = null;
        if (f.page() != null) {
            Optional<FeaturePage> lu = read.find(projectId, f.page().pageId());
            page = new PageView(f.page().pageId(), f.page().title(), pages.ref(f.page().pageId()).orElse(null),
                    lu.map(FeaturePage::version).orElse(null), lu.map(FeaturePage::updatedAt).orElse(null),
                    lu.map(p -> !p.verifiedAt().isBefore(f.checkedAt().minus(FeaturePage.FRESH))).orElse(false));
        }
        List<CandidateView> candidates = f.candidates().stream()
                .map(c -> new CandidateView(c.pageId(), c.title(), pages.ref(c.pageId()).orElse(null))).toList();
        return new View(f.mode().name(), f.state().name(), f.reason() == null ? null : f.reason().name(), epic, page,
                candidates, reliability.find(projectId).level(SourceOrigin.FEATURE), f.checkedAt(), refreshing);
    }
}
