package fr.kawamind.domain.exploration;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.util.HexFormat;
import java.util.List;

/**
 * Demande de l'agent principal transmise à l'exploration (025, research.md R8) : besoin et réponses
 * du questionnaire, plus le point d'intérêt d'une instruction qui désigne le document ; ou la
 * question de l'agent de la conversation. L'empreinte, aux blancs près, est la clé du cache.
 */
public record Demand(String text, String hash) {

    public static Demand of(String need, List<String> answers, String focus) {
        StringBuilder out = new StringBuilder("Besoin :\n").append(clean(need));
        List<String> given = answers == null ? List.of() : answers;
        if (!given.isEmpty()) {
            out.append("\n\nRéponses du questionnaire :");
            given.forEach(a -> out.append("\n- ").append(clean(a)));
        }
        if (focus != null && !focus.isBlank()) {
            out.append("\n\nPoint d'intérêt :\n").append(clean(focus));
        }
        String text = out.toString();
        return new Demand(text, sha256("spec\n" + text));
    }

    public static Demand ofQuestion(String question) {
        String text = clean(question);
        return new Demand(text, sha256("question\n" + text));
    }

    private static String clean(String s) {
        return Normalizer.normalize(s == null ? "" : s, Normalizer.Form.NFC).replaceAll("\\s+", " ").strip();
    }

    static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponible", e);
        }
    }
}
