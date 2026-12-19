package fr.kawamind.domain.knowledge;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** 036 (T020, research.md R7) : un même ADR dans la documentation et dans les sources du code. */
class AdrTwinsTest {

    static final UUID P = UUID.randomUUID();
    static final String ROOT = "src:" + UUID.randomUUID() + "/";

    static KnowledgeItem adr(String ref, int chunk, String title) {
        return KnowledgeItem.adr(P, ref, chunk, title, "corps", AdrStatus.Statement.of(AdrStatus.ACCEPTED, null),
                Instant.EPOCH, Instant.EPOCH);
    }

    @Test
    void memeNumeroEtMemeTitreNormalise() {
        var doc = adr("https://doc/adr/adr-3.html", 0, "ADR-3 : Choix du cache");
        var src = adr(ROOT + "docs/adr/0003-choix-du-cache.md", 0, "Choix du cache");
        assertThat(AdrTwins.of(List.of(doc, src, adr(ROOT + "docs/adr/0003-choix-du-cache.md", 1, "Choix du cache"))))
                .containsExactly(java.util.Map.entry(src.ref(), doc.ref()));
        assertThat(AdrTwins.of(List.of(adr("adr/0003-cache.html", 0, "3. Choix du Cache !"),
                adr(ROOT + "adr/3-cache.md", 0, "3. Choix du cache")))).hasSize(1);
    }

    @Test
    void memeNumeroTitresDifferentsRestentDeux() {
        assertThat(AdrTwins.of(List.of(adr("https://doc/adr/adr-3.html", 0, "ADR-3 : Choix du cache"),
                adr(ROOT + "docs/adr/0003-format-des-dates.md", 0, "Format des dates")))).isEmpty();
    }

    @Test
    void sansNumeroMemeTitre() {
        assertThat(AdrTwins.of(List.of(adr("https://doc/conception/persistance.html", 0, "Choix du mode de persistance"),
                adr(ROOT + "decisions/persistance.md", 0, "Choix du mode de persistance")))).hasSize(1);
    }

    @Test
    void numerosDifferentsOuMemeOrigineJamaisReunis() {
        assertThat(AdrTwins.of(List.of(adr("https://doc/adr/adr-3.html", 0, "ADR-3 : Choix du cache"),
                adr(ROOT + "docs/adr/0004-choix-du-cache.md", 0, "Choix du cache")))).isEmpty();
        assertThat(AdrTwins.of(List.of(adr("https://doc/adr/adr-3.html", 0, "ADR-3 : Choix du cache"),
                adr("https://autre/adr/adr-3.html", 0, "ADR-3 : Choix du cache")))).isEmpty();
        assertThat(AdrTwins.of(List.of(adr(ROOT + "a/adr/0003-choix-du-cache.md", 0, "Choix du cache"),
                adr(ROOT + "b/adr/0003-choix-du-cache.md", 0, "Choix du cache")))).isEmpty();
    }

    @Test
    void unJumeauParAdrDeLaDocumentation() {
        var doc = adr("https://doc/adr/adr-3.html", 0, "ADR-3 : Choix du cache");
        var a = adr(ROOT + "a/adr/0003-choix-du-cache.md", 0, "Choix du cache");
        var b = adr("src:" + UUID.randomUUID() + "/adr/0003-choix-du-cache.md", 0, "Choix du cache");
        assertThat(AdrTwins.of(List.of(doc, a, b))).hasSize(1).containsKey(a.ref());
    }
}
