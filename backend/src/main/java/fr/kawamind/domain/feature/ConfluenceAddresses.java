package fr.kawamind.domain.feature;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Adresses de pages Confluence citées par un texte Jira (029, R2) : liens wiki {@code [titre|url]} et
 * adresses nues, dans leur ordre, sans doublon.
 */
public final class ConfluenceAddresses {

    private static final Pattern URL = Pattern.compile("https?://[^\\s|\\]\\[\"'<>]+");
    private static final Pattern PAGE = Pattern.compile("(?:[?&]pageId=\\d+)|(?:/pages/\\d+)|(?:/display/[^/]+/.+)");

    private ConfluenceAddresses() {
    }

    /** Adresses du texte qui ressemblent à une page Confluence. */
    public static List<String> in(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        Set<String> found = new LinkedHashSet<>();
        Matcher m = URL.matcher(text);
        while (m.find()) {
            String url = trim(m.group());
            if (looksLikePage(url)) {
                found.add(url);
            }
        }
        return new ArrayList<>(found);
    }

    /** Vrai pour les trois formes d'adresse d'une page Confluence (016). */
    public static boolean looksLikePage(String url) {
        return url != null && PAGE.matcher(url).find();
    }

    /** Vrai si l'adresse est sur le serveur Confluence déclaré. */
    public static boolean sameHost(String url, String serverUrl) {
        return host(url).equalsIgnoreCase(host(serverUrl));
    }

    private static String host(String url) {
        try {
            String h = java.net.URI.create(url.strip()).getHost();
            return h == null ? "" : h;
        } catch (IllegalArgumentException e) {
            return "";
        }
    }

    private static String trim(String url) {
        String u = url;
        while (!u.isEmpty() && ".,;:)!?".indexOf(u.charAt(u.length() - 1)) >= 0) {
            u = u.substring(0, u.length() - 1);
        }
        return u;
    }
}
