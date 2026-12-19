package fr.kawamind.application.knowledge;

import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.project.DocSource;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Sources d'une indexation (005, research.md R2) : toutes ({@link #ALL}), ou celles que l'utilisateur
 * a choisies, désignées par {@code JIRA}, {@code ARCHITECTURE}, {@code SOURCES} (ADR des sources du
 * code, 036) et l'identifiant de chaque source de documentation.
 *
 * @param docSources sources de documentation choisies ; {@code null} pour toutes
 */
public record IndexationScope(boolean jira, Set<UUID> docSources, boolean architecture, boolean sources) {

    public static final String JIRA = "JIRA";
    public static final String ARCHITECTURE = "ARCHITECTURE";
    public static final String SOURCES = "SOURCES";
    public static final IndexationScope ALL = new IndexationScope(true, null, true, true);

    public IndexationScope(boolean jira, Set<UUID> docSources, boolean architecture) {
        this(jira, docSources, architecture, false);
    }

    public IndexationScope {
        docSources = docSources == null ? null : Set.copyOf(docSources);
    }

    /** Sources choisies parmi celles déclarées pour le projet ; refus d'un choix vide ou inconnu. */
    public static IndexationScope of(List<String> ids, List<DocSource> declared) {
        return of(ids, declared, false);
    }

    /** @param withRoots le projet a au moins une racine de sources : {@code SOURCES} est un choix */
    public static IndexationScope of(List<String> ids, List<DocSource> declared, boolean withRoots) {
        if (ids == null || ids.isEmpty()) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Choisir au moins une source à réindexer.");
        }
        Map<String, UUID> known = declared.stream()
                .collect(Collectors.toMap(s -> s.id().toString(), DocSource::id, (a, b) -> a));
        boolean jira = false;
        boolean architecture = false;
        boolean sources = false;
        Set<UUID> docs = new LinkedHashSet<>();
        for (String id : ids) {
            if (JIRA.equals(id)) {
                jira = true;
            } else if (ARCHITECTURE.equals(id)) {
                architecture = true;
            } else if (SOURCES.equals(id) && withRoots) {
                sources = true;
            } else if (id != null && known.containsKey(id)) {
                docs.add(known.get(id));
            } else {
                throw new DomainException(ErrorCode.VALIDATION_FAILED, "Source inconnue pour ce projet.");
            }
        }
        return new IndexationScope(jira, docs, architecture, sources);
    }

    /** Toutes les sources : la documentation peut retirer ce qu'elle n'a pas lu. */
    public boolean all() {
        return this.equals(ALL);
    }

    public boolean includes(DocSource source) {
        return docSources == null || docSources.contains(source.id());
    }
}
