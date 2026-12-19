package fr.kawamind.application.knowledge;

import static org.assertj.core.api.Assertions.assertThat;

import fr.kawamind.domain.knowledge.AdrStatus;
import fr.kawamind.domain.knowledge.KnowledgeItem;
import fr.kawamind.domain.project.Project;
import fr.kawamind.support.FakeEmbedding;
import fr.kawamind.support.InMemoryKnowledgeIndex;
import fr.kawamind.support.InMemoryKnowledgeSources;
import fr.kawamind.support.JiraWorld;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** 036 (T022) : compteurs de la connaissance du projet. */
class KnowledgeQueriesTest {

    static final UUID P = Project.DEFAULT_ID;
    static final Instant T = Instant.parse("2026-12-01T09:00:00Z");

    final JiraWorld w = new JiraWorld();
    final InMemoryKnowledgeIndex index = new InMemoryKnowledgeIndex();
    final InMemoryKnowledgeSources sources = new InMemoryKnowledgeSources();
    final FakeEmbedding embedding = new FakeEmbedding();
    final SynchronizeKnowledge sync = new SynchronizeKnowledge(w.projects, sources, w.docSources, w.docs, w.folder,
            w.fileStates, (workspace, ownership) -> null, w.jira, w.tracker, w.ticketLinks, index, embedding, w.clock);
    final KnowledgeQueries queries = new KnowledgeQueries(w.projects, index, sources, embedding,
            new Indexations(sync, w.projects, task -> { }, w.clock, false), w.jira);

    void adr(String ref, int chunk, String title) {
        index.save(KnowledgeItem.adr(P, ref, chunk, title, "corps", AdrStatus.Statement.of(AdrStatus.ACCEPTED, null), T,
                T), null, null);
    }

    @Test
    void compteurDesAdrSansLesJumeauxDesSources() {
        adr("adr/0003-choix-du-cache.html", 0, "3. Choix du cache");
        adr("adr/0003-choix-du-cache.html", 1, "3. Choix du cache");
        adr("adr/0004-dates.html", 0, "4. Format des dates");
        adr("src:" + UUID.randomUUID() + "/docs/adr/0003-choix-du-cache.md", 0, "Choix du cache");
        adr("src:" + UUID.randomUUID() + "/docs/adr/0007-files.md", 0, "Files de messages");

        assertThat(queries.status(P).adrs()).isEqualTo(3);
    }
}
