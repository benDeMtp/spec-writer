package fr.kawamind.application.exploration;

import static org.assertj.core.api.Assertions.assertThat;

import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.exploration.Demand;
import fr.kawamind.domain.exploration.Exploration;
import fr.kawamind.domain.exploration.ExplorationRequest;
import fr.kawamind.domain.exploration.RenderedPassage;
import fr.kawamind.domain.knowledge.KnowledgeKind;
import fr.kawamind.domain.knowledge.Provenance;
import fr.kawamind.domain.knowledge.ProjectKnowledge;
import fr.kawamind.domain.knowledge.SourceOrigin;
import fr.kawamind.domain.port.ModelCapacities;
import fr.kawamind.support.FakeExplorationLlm;
import fr.kawamind.support.InMemoryExplorationCache;
import java.time.Instant;
import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.Test;

/** T016 (025, research.md R1 à R5, R8) : explorer les documents coupés ou sans place. */
class ExploreKnowledgeTest {

    static final UUID P = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    static final Instant T = Instant.parse("2026-11-27T10:00:00Z");
    static final String LONG = "# Objet\nLes règles des rendez-vous.\n\n# Conflits d'agenda\n"
            + "Lorsqu'une modification crée un chevauchement, le commercial est alerté.\n";
    static final Provenance SOURCE = new Provenance(SourceOrigin.ATTACHMENT, null, null);

    final FakeExplorationLlm llm = new FakeExplorationLlm();
    final InMemoryExplorationCache cache = new InMemoryExplorationCache();
    Instant now = T;

    ExploreKnowledge explore(OptionalInt tokens) {
        ModelCapacities capacities = new ModelCapacities() {
            @Override
            public OptionalInt promptTokens() {
                return tokens;
            }

            @Override
            public List<fr.kawamind.domain.settings.ModelCapacity> all() {
                return List.of();
            }
        };
        return new ExploreKnowledge(llm, cache, new ExplorationModel(capacities), () -> now, "empreinte", 4);
    }

    ExploreKnowledge explore() {
        return explore(OptionalInt.empty());
    }

    static ExplorationRequest request(String ref, String text, boolean cut) {
        return new ExplorationRequest(ref, "Règles", ExplorationRequest.Kind.ATTACHED, text, SOURCE, 8_000, cut);
    }

    static ProjectKnowledge knowledge(ExplorationRequest... requests) {
        List<ProjectKnowledge.Entry> entries = java.util.Arrays.stream(requests).filter(ExplorationRequest::cut)
                .map(r -> new ProjectKnowledge.Entry(KnowledgeKind.DOC_SECTION, null, r.ref(), 0, r.title(), null, false,
                        "# Objet\nLes règles des rendez-vous.\n\n[document tronqué]", "h", null, true, SOURCE))
                .toList();
        return new ProjectKnowledge("", null, entries, List.of(), List.of(), List.of())
                .withToExplore(List.of(requests));
    }

    final Demand demand = Demand.of("Gérer les conflits d'agenda", List.of("Les commerciaux"), null);

    @Test
    void unDocumentCoupeEstTransmisParSesPassagesVerifies() {
        llm.passages("joint:Regles.docx", new RenderedPassage(1,
                "Lorsqu'une modification crée un chevauchement, le commercial est alerté."),
                new RenderedPassage(1, "Un passage inventé que le document ne contient pas."));

        ProjectKnowledge k = explore().apply(P, knowledge(request("joint:Regles.docx", LONG, true)), demand);

        assertThat(k.toExplore()).isEmpty();
        assertThat(k.entries()).singleElement().satisfies(e -> {
            assertThat(e.text()).contains("le commercial est alerté").doesNotContain("[document tronqué]");
            assertThat(e.designated()).isTrue();
        });
        assertThat(k.explorations()).singleElement().satisfies(x -> {
            assertThat(x.outcome()).isEqualTo(Exploration.Outcome.EXPLORED);
            assertThat(x.passages()).singleElement().satisfies(p -> assertThat(p.section()).isEqualTo(1));
            assertThat(x.discarded()).isEqualTo(1);
            assertThat(x.fallback()).isEqualTo("NOT_SET");
            assertThat(x.reused()).isFalse();
        });
        assertThat(llm.prompts.getFirst().demand()).contains("conflits d'agenda");
        assertThat(llm.prompts.getFirst().sections()).hasSize(2);
        assertThat(llm.models).containsExactly("<génération>");
    }

    @Test
    void uneExplorationGardeeEstReutiliseeSansAppel() {
        llm.passages("joint:Regles.docx", new RenderedPassage(1, "le commercial est alerté."));
        explore().apply(P, knowledge(request("joint:Regles.docx", LONG, true)), demand);
        now = T.plusSeconds(3600);

        ProjectKnowledge k = explore().apply(P, knowledge(request("joint:Regles.docx", LONG, true)), demand);

        assertThat(llm.prompts).hasSize(1);
        assertThat(k.explorations()).singleElement().satisfies(x -> {
            assertThat(x.reused()).isTrue();
            assertThat(x.reusedAt()).isEqualTo(T);
            assertThat(x.title()).isEqualTo("Règles");
        });
        // une autre demande, ou un document modifié, relance l'exploration
        explore().apply(P, knowledge(request("joint:Regles.docx", LONG, true)),
                Demand.of("Autre besoin", List.of(), null));
        explore().apply(P, knowledge(request("joint:Regles.docx", LONG + "\nAjout.", true)), demand);
        assertThat(llm.prompts).hasSize(3);
    }

    @Test
    void lesDocumentsSontExploresEnMemeTemps() {
        llm.barrier = new CountDownLatch(2);
        llm.passages("joint:A.docx", new RenderedPassage(1, "le commercial est alerté."));
        llm.passages("joint:B.docx", new RenderedPassage(0, "Les règles des rendez-vous."));

        ProjectKnowledge k = explore().apply(P, knowledge(request("joint:A.docx", LONG, true),
                request("joint:B.docx", LONG, true)), demand);

        assertThat(k.explorations()).extracting(Exploration::outcome).containsOnly(Exploration.Outcome.EXPLORED);
        assertThat(k.explorations()).extracting(Exploration::ref).containsExactly("joint:A.docx", "joint:B.docx");
    }

    @Test
    void unEchecRameneLeDocumentCoupeEtNEstPasGarde() {
        llm.failures.put("joint:Regles.docx", ErrorCode.LLM_UNAVAILABLE);

        ProjectKnowledge k = explore().apply(P, knowledge(request("joint:Regles.docx", LONG, true)), demand);

        assertThat(k.entries()).singleElement().satisfies(e -> assertThat(e.text()).endsWith("[document tronqué]"));
        assertThat(k.explorations()).singleElement().satisfies(x -> {
            assertThat(x.outcome()).isEqualTo(Exploration.Outcome.FAILED);
            assertThat(x.failure()).isEqualTo("le modèle d'exploration n'a pas répondu");
        });
        assertThat(cache.kept).isEmpty();
    }

    @Test
    void unDocumentSansPlaceExploreGagneUnePlace() {
        llm.passages("joint:Regles.docx", new RenderedPassage(1, "le commercial est alerté."));

        ProjectKnowledge k = explore().apply(P, knowledge(request("joint:Regles.docx", LONG, false)), demand);

        assertThat(k.entries()).singleElement().satisfies(e -> {
            assertThat(e.ref()).isEqualTo("joint:Regles.docx");
            assertThat(e.text()).isEqualTo("le commercial est alerté.");
            assertThat(e.provenance()).isEqualTo(SOURCE);
            assertThat(e.designated()).isTrue();
        });
    }

    @Test
    void rienDePertinentRetireLeDocumentCoupe() {
        llm.passages("joint:Regles.docx");

        ProjectKnowledge k = explore().apply(P, knowledge(request("joint:Regles.docx", LONG, true)), demand);

        assertThat(k.entries()).isEmpty();
        assertThat(k.explorations()).singleElement()
                .satisfies(x -> assertThat(x.outcome()).isEqualTo(Exploration.Outcome.NOTHING));
        assertThat(cache.kept).hasSize(1);
    }

    @Test
    void unDocumentPlusLongQueLaFenetreEstExploreEnMorceaux() {
        // 40 000 tokens : fenêtre de 100 000 caractères ; trois sections de 60 000 caractères
        String part = "x".repeat(59_000) + " fin.";
        String doc = "# Un\n" + part + "\n\n# Deux\n" + part + "\n\n# Trois\nLe commercial est alerté en dernier.\n";
        llm.answers.put("joint:Long.docx", p -> new fr.kawamind.domain.port.ExplorationLlm.Rendered(
                p.piece() == p.pieces() ? List.of(new RenderedPassage(2, "Le commercial est alerté en dernier."))
                        : List.of(), p.piece() != p.pieces()));

        ProjectKnowledge k = explore(OptionalInt.of(40_000)).apply(P, knowledge(request("joint:Long.docx", doc, true)),
                demand);

        assertThat(llm.prompts).hasSizeGreaterThan(1);
        assertThat(llm.prompts).allSatisfy(p -> assertThat(p.sections().stream().mapToInt(s -> s.body().length()).sum())
                .isLessThanOrEqualTo(100_000));
        assertThat(k.explorations().getFirst().passages()).singleElement()
                .satisfies(p -> assertThat(p.section()).isEqualTo(2));
    }

    @Test
    void lesPassagesSontPlafonnesALaPart() {
        StringBuilder doc = new StringBuilder();
        RenderedPassage[] many = new RenderedPassage[5];
        for (int i = 0; i < 5; i++) {
            String sentence = "Règle " + i + " : " + "y".repeat(2_000) + ".";
            doc.append("# S").append(i).append('\n').append(sentence).append("\n\n");
            many[i] = new RenderedPassage(i, sentence);
        }
        llm.passages("joint:Regles.docx", many);

        ProjectKnowledge k = explore().apply(P, knowledge(request("joint:Regles.docx", doc.toString(), true)), demand);

        Exploration x = k.explorations().getFirst();
        assertThat(x.chars()).isLessThanOrEqualTo(8_000);
        assertThat(x.overflow()).isEqualTo(2);
    }

    @Test
    void rienAExplorerRienNeChange() {
        ProjectKnowledge k = new ProjectKnowledge("Fiche", T, List.of(), List.of(), List.of(), List.of());
        assertThat(explore().apply(P, k, demand)).isSameAs(k);
        assertThat(llm.prompts).isEmpty();
    }
}
