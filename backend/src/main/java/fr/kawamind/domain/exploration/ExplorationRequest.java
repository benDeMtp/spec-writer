package fr.kawamind.domain.exploration;

import fr.kawamind.domain.knowledge.Provenance;

/**
 * Document à explorer (025, research.md R1) : coupé ou sans place dans sa part. {@code text} est le
 * texte entier ; {@code part} la place de ses passages chez l'agent principal ; {@code contentHash}
 * l'empreinte du texte entier, clé du cache.
 */
public record ExplorationRequest(String ref, String title, Kind kind, String text, Provenance provenance, int part,
        boolean cut, String contentHash) {

    /** Désigné par @, joint à la session, trouvé dans un dossier synchronisé. */
    public enum Kind {
        DESIGNATED, ATTACHED, FOUND
    }

    public ExplorationRequest {
        text = text == null ? "" : text;
        contentHash = contentHash == null ? Demand.sha256(title + "\n" + text) : contentHash;
    }

    public ExplorationRequest(String ref, String title, Kind kind, String text, Provenance provenance, int part,
            boolean cut) {
        this(ref, title, kind, text, provenance, part, cut, null);
    }
}
