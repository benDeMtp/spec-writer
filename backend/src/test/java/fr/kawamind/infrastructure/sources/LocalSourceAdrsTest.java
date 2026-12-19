package fr.kawamind.infrastructure.sources;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assumptions.assumeThat;

import fr.kawamind.domain.knowledge.AdrStatus;
import fr.kawamind.domain.knowledge.KnowledgeKind;
import fr.kawamind.domain.port.DocumentationReader.Page;
import fr.kawamind.domain.port.SourceAdrReader;
import fr.kawamind.domain.port.SourceAdrReader.Reason;
import fr.kawamind.domain.port.SourceAdrReader.Result;
import fr.kawamind.domain.port.SourceTree;
import fr.kawamind.domain.port.SourceTree.Limits;
import fr.kawamind.domain.sources.SourceRoot;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 036 (T010, research.md R3, R4) : ADR versionnés dans une racine de sources. */
class LocalSourceAdrsTest {

    @TempDir
    Path dir;

    final LocalSourceAdrs reader = new LocalSourceAdrs();

    static final String CACHE = """
            # 3. Choix du cache

            Statut : Accepté

            ## Contexte
            Jira répond lentement.

            ## Décision
            Un cache local des tickets.
            """;

    Result read(SourceRoot root) {
        return reader.read(root, Limits.DEFAULT, () -> false);
    }

    List<String> paths(Result r, SourceRoot root) {
        return r.pages().stream().map(p -> p.ref().substring(SourceAdrReader.prefix(root.id()).length())).sorted().toList();
    }

    @Test
    void adrDUnDossierConventionnelAvecSonStatut() throws Exception {
        LocalSourceTreeTest.write(dir.resolve("docs/adr/0003-choix-du-cache.md"), CACHE);
        SourceRoot root = LocalSourceTreeTest.root(dir);
        Result r = read(root);
        assertThat(r.problem()).isNull();
        assertThat(r.complete()).isTrue();
        Page page = r.pages().getFirst();
        assertThat(page.ref()).isEqualTo("src:" + root.id() + "/docs/adr/0003-choix-du-cache.md");
        assertThat(page.title()).isEqualTo("3. Choix du cache");
        assertThat(page.updatedAt()).isNotNull();
        assertThat(page.sections()).allSatisfy(sec -> {
            assertThat(sec.kind()).isEqualTo(KnowledgeKind.ADR);
            assertThat(sec.adr()).isEqualTo(AdrStatus.Statement.of(AdrStatus.ACCEPTED, null));
        });
    }

    @Test
    void toutesLesConventionsMarkdownEtAsciiDoc() throws Exception {
        for (String path : List.of("doc/adr/0001-a.md", "adrs/0002-b.markdown", "decisions/c.md",
                "docs/architecture/decisions/0004-d.adoc", "services/api/docs/adr/0005-e.md")) {
            LocalSourceTreeTest.write(dir.resolve(path), "# Titre\n\nStatut : Proposé\n");
        }
        SourceRoot root = LocalSourceTreeTest.root(dir);
        assertThat(paths(read(root), root)).containsExactly("adrs/0002-b.markdown", "decisions/c.md",
                "doc/adr/0001-a.md", "docs/architecture/decisions/0004-d.adoc", "services/api/docs/adr/0005-e.md");
    }

    @Test
    void titreAsciiDocSinonNomDuFichier() throws Exception {
        LocalSourceTreeTest.write(dir.resolve("adr/0006-files.adoc"), "= Files d'attente\n\n== Décision\nKafka.\n");
        LocalSourceTreeTest.write(dir.resolve("adr/0007-sans-titre.md"), "Statut : Accepté\n\nPas de titre.\n");
        SourceRoot root = LocalSourceTreeTest.root(dir);
        assertThat(read(root).pages()).extracting(Page::title).containsExactlyInAnyOrder("Files d'attente",
                "0007-sans-titre");
    }

    @Test
    void indexModelesEtAutresFichiersNeSontPasLus() throws Exception {
        LocalSourceTreeTest.write(dir.resolve("docs/adr/README.md"), "# ADR\n- [3](0003-x.md)\n");
        LocalSourceTreeTest.write(dir.resolve("docs/adr/index.md"), "# Index\n");
        LocalSourceTreeTest.write(dir.resolve("docs/adr/template.md"), "# Titre\n## Contexte\n## Décision\n");
        LocalSourceTreeTest.write(dir.resolve("docs/adr/0000-utiliser-des-adr.md"), "# Utiliser des ADR\n");
        LocalSourceTreeTest.write(dir.resolve("docs/adr/schema.png"), "png");
        LocalSourceTreeTest.write(dir.resolve("docs/guide.md"), "# Guide\n## Décision\n## Contexte\n## Statut\n");
        LocalSourceTreeTest.write(dir.resolve("src/Main.java"), "class Main {}");
        assertThat(read(LocalSourceTreeTest.root(dir)).pages()).isEmpty();
    }

    @Test
    void fichiersSensiblesExclusEtIgnoresParGitJamaisLus() throws Exception {
        LocalSourceTreeTest.write(dir.resolve("docs/adr/secret-0004.md"), CACHE);
        LocalSourceTreeTest.write(dir.resolve("old/adr/0001-ancien.md"), CACHE);
        LocalSourceTreeTest.write(dir.resolve("gen/adr/0001-genere.md"), CACHE);
        LocalSourceTreeTest.write(dir.resolve(".gitignore"), "gen/\n");
        LocalSourceTreeTest.write(dir.resolve("node_modules/x/adr/0001-dep.md"), CACHE);
        assertThat(read(LocalSourceTreeTest.root(dir, "old/**")).pages()).isEmpty();
    }

    @Test
    void lienSymboliqueJamaisSuivi() throws Exception {
        Path outside = Files.createDirectories(dir.resolve("dehors"));
        LocalSourceTreeTest.write(outside.resolve("0009-dehors.md"), CACHE);
        Path project = Files.createDirectories(dir.resolve("projet/docs"));
        try {
            Files.createSymbolicLink(project.resolve("adr"), outside);
        } catch (UnsupportedOperationException | java.io.IOException e) {
            assumeThat(false).as("liens symboliques indisponibles").isTrue();
        }
        assertThat(read(LocalSourceTreeTest.root(dir.resolve("projet"))).pages()).isEmpty();
    }

    @Test
    void tropGrosOuBinaireIgnoreEtDit() throws Exception {
        LocalSourceTreeTest.write(dir.resolve("adr/0001-gros.md"), "# Gros\n" + "x".repeat(200));
        Files.createDirectories(dir.resolve("adr"));
        Files.write(dir.resolve("adr/0002-binaire.md"), new byte[] {'#', ' ', 0, 1, 2});
        Result r = reader.read(LocalSourceTreeTest.root(dir), new Limits(100, Duration.ofSeconds(10), 100, 10), () -> false);
        assertThat(r.pages()).isEmpty();
        assertThat(r.skipped()).extracting(SourceAdrReader.Skipped::path, SourceAdrReader.Skipped::reason)
                .containsExactlyInAnyOrder(org.assertj.core.groups.Tuple.tuple("adr/0001-gros.md", Reason.TOO_LARGE),
                        org.assertj.core.groups.Tuple.tuple("adr/0002-binaire.md", Reason.BINARY));
    }

    @Test
    void racineAbsente() {
        Result r = read(LocalSourceTreeTest.root(dir.resolve("absente")));
        assertThat(r.problem()).isEqualTo(SourceTree.RootProblem.NOT_FOUND);
        assertThat(r.complete()).isFalse();
    }
}
