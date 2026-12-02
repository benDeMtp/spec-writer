package fr.kawamind.domain.conversation;

import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Référence de l'objet affiché par l'écran d'où part une question (028, R2) : une story, une version
 * de sa spécification, un ticket Jira. Le navigateur n'envoie que cette référence ; l'objet est relu
 * côté serveur. Forme gardée avec le message : {@code <session>}, {@code <session>@v<n>}, {@code <clé>}.
 */
public record ScreenRef(ScreenKind kind, UUID sessionId, Integer version, String key) {

    private static final Pattern KEY = Pattern.compile("[A-Z][A-Z0-9_]+-\\d+");
    private static final Pattern VERSION_REF = Pattern.compile("([0-9a-fA-F-]{36})@v(\\d+)");

    public ScreenRef {
        if (kind == null) {
            throw invalid();
        }
        switch (kind) {
            case STORY -> {
                if (sessionId == null) {
                    throw invalid();
                }
                version = null;
                key = null;
            }
            case VERSION -> {
                if (sessionId == null || version == null || version < 1) {
                    throw invalid();
                }
                key = null;
            }
            case JIRA_ISSUE -> {
                key = key == null ? "" : key.strip();
                if (!KEY.matcher(key).matches()) {
                    throw invalid();
                }
                sessionId = null;
                version = null;
            }
        }
    }

    public static ScreenRef story(UUID sessionId) {
        return new ScreenRef(ScreenKind.STORY, sessionId, null, null);
    }

    public static ScreenRef version(UUID sessionId, int version) {
        return new ScreenRef(ScreenKind.VERSION, sessionId, version, null);
    }

    public static ScreenRef issue(String key) {
        return new ScreenRef(ScreenKind.JIRA_ISSUE, null, null, key);
    }

    /** Forme gardée avec le message. */
    public String ref() {
        return switch (kind) {
            case STORY -> sessionId.toString();
            case VERSION -> sessionId + "@v" + version;
            case JIRA_ISSUE -> key;
        };
    }

    /** Inverse de {@link #ref()}. */
    public static ScreenRef parse(ScreenKind kind, String ref) {
        Objects.requireNonNull(kind);
        String r = ref == null ? "" : ref.strip();
        try {
            return switch (kind) {
                case STORY -> story(UUID.fromString(r));
                case VERSION -> {
                    Matcher m = VERSION_REF.matcher(r);
                    if (!m.matches()) {
                        throw invalid();
                    }
                    yield version(UUID.fromString(m.group(1)), Integer.parseInt(m.group(2)));
                }
                case JIRA_ISSUE -> issue(r);
            };
        } catch (IllegalArgumentException e) {
            throw invalid();
        }
    }

    private static DomainException invalid() {
        return new DomainException(ErrorCode.VALIDATION_FAILED, "Le contexte de l'écran n'est pas valide.");
    }
}
