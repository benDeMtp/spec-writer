package fr.kawamind.application.feature;

import fr.kawamind.application.settings.ConfluenceAccess;
import fr.kawamind.domain.feature.FeaturePage;
import fr.kawamind.domain.port.ClockPort;
import fr.kawamind.domain.port.ConfluenceClient;
import fr.kawamind.domain.port.ConfluenceClient.ConfluenceException;
import fr.kawamind.domain.port.DocumentationReader;
import fr.kawamind.domain.port.FeaturePageRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jboss.logging.Logger;

/**
 * Lecture d'une page de feature, même hors des racines indexées (029, R3, R8) : gardée en cache par
 * version, sa version est vérifiée au plus une fois par minute ; Confluence injoignable, le cache sert
 * et la page est marquée non vérifiée ; supprimée ou protégée, elle est illisible.
 */
public class ReadFeaturePage {

    private static final Logger LOG = Logger.getLogger(ReadFeaturePage.class);

    /** Issue d'une lecture. */
    public enum Status {
        /** Texte disponible ; {@code verified} dit si la version vient d'être confirmée. */
        READ,
        /** Supprimée, protégée ou illisible avec le compte de l'utilisateur. */
        UNREADABLE,
        /** Confluence injoignable et aucune lecture antérieure. */
        UNAVAILABLE,
        /** Aucun serveur Confluence déclaré. */
        NOT_CONFIGURED
    }

    public record Outcome(Status status, FeaturePage page, boolean verified) {
        static Outcome read(FeaturePage page, boolean verified) {
            return new Outcome(Status.READ, page, verified);
        }

        static Outcome of(Status status) {
            return new Outcome(status, null, false);
        }
    }

    private final ConfluenceAccess access;
    private final ConfluenceClient client;
    private final FeaturePageRepository pages;
    private final ClockPort clock;

    public ReadFeaturePage(ConfluenceAccess access, ConfluenceClient client, FeaturePageRepository pages,
            ClockPort clock) {
        this.access = access;
        this.client = client;
        this.pages = pages;
        this.clock = clock;
    }

    public Outcome read(UUID projectId, String pageId) {
        Instant now = clock.now();
        Optional<FeaturePage> cached = pages.find(projectId, pageId);
        if (cached.isPresent() && !cached.get().stale(now)) {
            return Outcome.read(cached.get(), true);
        }
        Optional<ConfluenceClient.Endpoint> endpoint = access.endpoint();
        if (endpoint.isEmpty()) {
            return cached.map(p -> Outcome.read(p, false)).orElse(Outcome.of(Status.NOT_CONFIGURED));
        }
        try {
            ConfluenceClient.PageInfo info = client.page(endpoint.get(), pageId);
            if (cached.isPresent() && cached.get().version() == info.version()) {
                FeaturePage verified = cached.get().verified(now);
                pages.save(verified);
                return Outcome.read(verified, true);
            }
            String ref = ConfluenceClient.pageRef(endpoint.get().serverUrl(), pageId);
            DocumentationReader.Page content = client.content(endpoint.get(), pageId, ref);
            FeaturePage fresh = new FeaturePage(projectId, pageId, info.title(), Math.max(1, info.version()),
                    info.updatedAt(), sections(content), now, now);
            pages.save(fresh);
            return Outcome.read(fresh, true);
        } catch (ConfluenceException e) {
            return switch (e.failure()) {
                case NOT_FOUND, FORBIDDEN, NOT_A_PAGE -> {
                    LOG.infof("Feature : page %s illisible (%s)", pageId, e.failure());
                    yield Outcome.of(Status.UNREADABLE);
                }
                default -> {
                    LOG.infof("Feature : page %s non vérifiée (%s)", pageId, e.failure());
                    yield cached.map(p -> Outcome.read(p, false)).orElse(Outcome.of(Status.UNAVAILABLE));
                }
            };
        }
    }

    /** Référence de la page, sans ancre : celle de l'index pour une page aussi indexée. */
    public Optional<String> ref(String pageId) {
        return access.endpoint().map(e -> ConfluenceClient.pageRef(e.serverUrl(), pageId));
    }

    /** Morceaux d'une même section réunis, dans l'ordre de la page (R3). */
    static List<FeaturePage.Section> sections(DocumentationReader.Page content) {
        Map<String, StringBuilder> texts = new LinkedHashMap<>();
        Map<String, String> titles = new LinkedHashMap<>();
        for (DocumentationReader.Section s : content.sections()) {
            String ref = s.ref() == null ? "" : s.ref();
            texts.computeIfAbsent(ref, k -> new StringBuilder());
            titles.putIfAbsent(ref, s.title());
            StringBuilder b = texts.get(ref);
            if (!b.isEmpty()) {
                b.append("\n\n");
            }
            b.append(s.body() == null ? "" : s.body().strip());
        }
        List<FeaturePage.Section> out = new ArrayList<>();
        texts.forEach((ref, text) -> {
            int hash = ref.indexOf('#');
            out.add(new FeaturePage.Section(hash < 0 ? "" : ref.substring(hash + 1), titles.get(ref), text.toString()));
        });
        if (out.isEmpty() && content.text() != null && !content.text().isBlank()) {
            out.add(new FeaturePage.Section("", null, content.text()));
        }
        return out;
    }
}
