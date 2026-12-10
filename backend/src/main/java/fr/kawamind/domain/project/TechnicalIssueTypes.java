package fr.kawamind.domain.project;

import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Types de ticket Jira importés comme stories techniques, réglés par projet (030, R10) : 0 à 20
 * types, 1 à 100 caractères, sans doublon (sans casse). Vide par défaut : toute story importée est
 * fonctionnelle.
 */
public record TechnicalIssueTypes(List<String> issueTypes) {

    public static final int MAX_TYPES = 20;
    public static final int MAX_LENGTH = 100;
    public static final TechnicalIssueTypes NONE = new TechnicalIssueTypes(List.of());

    public TechnicalIssueTypes {
        issueTypes = List.copyOf(issueTypes);
    }

    /** Types saisis : nettoyés, doublons retirés sans erreur, puis contrôlés. */
    public static TechnicalIssueTypes of(List<String> raw) {
        List<String> kept = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String type : raw == null ? List.<String>of() : raw) {
            String value = type == null ? "" : type.strip();
            if (value.isEmpty() || value.length() > MAX_LENGTH) {
                throw new DomainException(ErrorCode.VALIDATION_FAILED,
                        "Un type de ticket fait de 1 à 100 caractères.");
            }
            if (seen.add(key(value))) {
                kept.add(value);
            }
        }
        if (kept.size() > MAX_TYPES) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "20 types de ticket au plus.");
        }
        return new TechnicalIssueTypes(kept);
    }

    /** Le type d'un ticket importé propose une story technique ; un type inconnu (nul), non. */
    public boolean proposes(String issueType) {
        if (issueType == null || issueType.isBlank()) {
            return false;
        }
        String wanted = key(issueType.strip());
        return issueTypes.stream().anyMatch(t -> key(t).equals(wanted));
    }

    private static String key(String value) {
        return value.toLowerCase(Locale.ROOT);
    }
}
