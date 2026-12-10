package fr.kawamind.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.kawamind.domain.knowledge.ArchScope;
import fr.kawamind.domain.knowledge.ArchitectureModel;
import fr.kawamind.domain.knowledge.KnowledgeKind;
import fr.kawamind.domain.knowledge.KnowledgeSelection;
import fr.kawamind.domain.knowledge.ProjectKnowledge;
import fr.kawamind.domain.llm.Contradiction;
import fr.kawamind.domain.llm.ProposedQuestion;
import fr.kawamind.domain.port.SessionRepository;
import fr.kawamind.domain.port.SpecificationRepository;
import fr.kawamind.domain.project.Project;
import fr.kawamind.domain.question.QuestionState;
import fr.kawamind.domain.question.QuestionTheme;
import fr.kawamind.domain.question.Questionnaire;
import fr.kawamind.domain.session.Need;
import fr.kawamind.domain.session.Session;
import fr.kawamind.domain.specification.MarkdownRenderer;
import fr.kawamind.domain.specification.SourceRef;
import fr.kawamind.domain.specification.SpecificationContent;
import fr.kawamind.domain.specification.SpecificationVersion;
import fr.kawamind.domain.specification.Specs;
import fr.kawamind.domain.specification.VersionOrigin;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

@QuarkusTest
@org.junit.jupiter.api.parallel.Isolated
class SessionPersistenceIT {

    static final Instant T0 = Instant.parse("2026-10-30T09:00:00Z");

    @Inject
    SessionRepository sessions;

    @Inject
    SpecificationRepository versions;

    @Inject
    jakarta.persistence.EntityManager em;

    Session session() {
        return Session.start(UUID.randomUUID(), Project.DEFAULT_ID,
                Need.of("Les employés doivent pouvoir réserver une salle de réunion pour une durée donnée."), null, T0);
    }

    Questionnaire questionnaire() {
        return Questionnaire.empty().addBatch(List.of(
                        new ProposedQuestion(QuestionTheme.GOAL, "Quel objectif ?", "Pour cadrer", List.of("A", "B"), "A", List.of()),
                        new ProposedQuestion(QuestionTheme.ERRORS, "Et si la salle est prise ?", "Cas d'erreur", List.of(), null,
                                List.of())),
                List.of(new Contradiction("Gratuit ou payant", "Le service est-il payant ?")), Set.of(QuestionTheme.ACTORS),
                UUID::randomUUID);
    }

    @Test
    void sessionEtQuestionnaireRelusALIdentique() {
        Session s = session();
        Questionnaire q = questionnaire();
        UUID first = q.active().get(1).id();
        UUID second = q.active().get(2).id();
        q = q.answer(first, "Éviter les doublons", T0).skip(second, T0.plusSeconds(1));
        sessions.save(s, q);

        assertThat(sessions.find(s.id())).contains(s);
        Questionnaire reloaded = sessions.questionnaire(s.id()).orElseThrow();
        assertThat(reloaded).isEqualTo(q);
        assertThat(reloaded.coveredByNeed()).containsExactly(QuestionTheme.ACTORS);
        assertThat(reloaded.question(second).orElseThrow().answer().assumption()).isTrue();

        // une réponse retirée est supprimée, une question devenue obsolète est conservée
        sessions.save(s.answerChanged(T0.plusSeconds(5)), reloaded.markObsolete(Set.of(first)));
        Questionnaire after = sessions.questionnaire(s.id()).orElseThrow();
        assertThat(after.question(first).orElseThrow().state()).isEqualTo(QuestionState.OBSOLETE);
        assertThat(after.question(first).orElseThrow().answer()).isNull();
        assertThat(sessions.list()).extracting(fr.kawamind.domain.session.SessionListing::id).contains(s.id());
    }

    @Test
    void laNatureEstRelueEtUneLigneAnterieureEstFonctionnelle() {
        Session technical = Session.start(UUID.randomUUID(), Project.DEFAULT_ID,
                Need.of("Migrer la CD des modules vers GitLab CI et Helm, sans interruption des livraisons."), null,
                fr.kawamind.domain.session.StoryNature.TECHNICAL, T0);
        sessions.save(technical, Questionnaire.empty());
        assertThat(sessions.find(technical.id()).orElseThrow().nature())
                .isEqualTo(fr.kawamind.domain.session.StoryNature.TECHNICAL);
        assertThat(sessions.list()).filteredOn(l -> l.id().equals(technical.id()))
                .extracting(fr.kawamind.domain.session.SessionListing::nature)
                .containsExactly(fr.kawamind.domain.session.StoryNature.TECHNICAL);

        // une ligne d'avant V41 reçoit la valeur par défaut de la colonne ajoutée
        assertThat(em.createNativeQuery("select dflt_value from pragma_table_info('session') where name = 'nature'")
                .getSingleResult()).isEqualTo("'FUNCTIONAL'");
    }

    @Test
    void versionsParNumeroEtEmpreinte() {
        Session s = session();
        sessions.save(s, Questionnaire.empty());
        SpecificationContent content = Specs.valid();
        assertThat(versions.lastNumber(s.id())).isZero();
        SpecificationVersion v1 = new SpecificationVersion(UUID.randomUUID(), s.id(), 1, content, "fp-1",
                VersionOrigin.GENERATED, MarkdownRenderer.render(content, s.language()), T0.truncatedTo(ChronoUnit.MILLIS));
        versions.save(v1);
        versions.save(new SpecificationVersion(UUID.randomUUID(), s.id(), 2, content, "fp-2", VersionOrigin.GENERATED,
                v1.markdown(), T0));

        assertThat(versions.find(s.id(), 1)).contains(v1);
        assertThat(versions.findByFingerprint(s.id(), "fp-2").orElseThrow().number()).isEqualTo(2);
        assertThat(versions.findByFingerprint(s.id(), "autre")).isEmpty();
        assertThat(versions.list(s.id())).extracting(SpecificationVersion::number).containsExactly(1, 2);
        assertThat(versions.lastNumber(s.id())).isEqualTo(2);
        // numéro unique par session
        assertThatThrownBy(() -> versions.save(new SpecificationVersion(UUID.randomUUID(), s.id(), 2, content, "x",
                VersionOrigin.GENERATED, "x", T0))).isInstanceOf(RuntimeException.class);
    }

    /** 027 : la dernière version de chaque session (numéro et date), lue en une fois. */
    @Test
    void derniereVersionParSession() {
        Session a = session();
        Session b = session();
        Session none = session();
        sessions.save(a, Questionnaire.empty());
        sessions.save(b, Questionnaire.empty());
        sessions.save(none, Questionnaire.empty());
        SpecificationContent content = Specs.valid();
        versions.save(new SpecificationVersion(UUID.randomUUID(), a.id(), 1, content, "a1", VersionOrigin.GENERATED, "x", T0));
        versions.save(new SpecificationVersion(UUID.randomUUID(), a.id(), 3, content, "a3", VersionOrigin.GENERATED, "x",
                T0.plusSeconds(60)));
        versions.save(new SpecificationVersion(UUID.randomUUID(), b.id(), 1, content, "b1", VersionOrigin.GENERATED, "x",
                T0.plusSeconds(5)));

        var latest = versions.latest(List.of(a.id(), b.id(), none.id()));

        assertThat(latest.get(a.id())).isEqualTo(new SpecificationRepository.Latest(3, T0.plusSeconds(60)));
        assertThat(latest.get(b.id())).isEqualTo(new SpecificationRepository.Latest(1, T0.plusSeconds(5)));
        assertThat(latest).doesNotContainKey(none.id());
        assertThat(versions.latest(List.of())).isEmpty();
    }

    /** T110 : la sélection de connaissance et les écarts aux ADR sont relus à l'identique (research.md R24). */
    @Test
    void connaissanceEtEcartsAuxAdrRelus() {
        Session s = session();
        sessions.save(s, Questionnaire.empty());
        SpecificationContent base = Specs.valid();
        SpecificationContent content = new SpecificationContent(base.title(), base.summary(), base.details(),
                List.of(Specs.useCase("UC-01", SourceRef.knowledge(SourceRef.Kind.JIRA_ISSUE, "FACT-7", ""))),
                base.scenarios(), base.assumptions(), base.requirements(), List.of(new SpecificationContent.AdrDeviation(
                        "facturation/adr/adr-005.html", "Asynchrone", "Appel synchrone")));
        ProjectKnowledge used = new ProjectKnowledge("Fiche", T0.truncatedTo(ChronoUnit.MILLIS), List.of(
                new ProjectKnowledge.Entry(KnowledgeKind.TICKET, null, "FACT-7", 0, "Annuler", "Terminé", true, "Texte",
                        "h1")),
                List.of(new KnowledgeSelection.ImpactedModule("Comptabilité", ArchScope.COMMON)),
                List.of(new ArchitectureModel.Exchange("A", "B", ArchitectureModel.Exchange.Kind.MISSING, null)),
                List.of(new ArchitectureModel.DeploymentFact(ArchitectureModel.DeploymentFact.Kind.NOT_DEPLOYED, "A",
                        null)));
        SpecificationVersion v = new SpecificationVersion(UUID.randomUUID(), s.id(), 1, content, "fp-k",
                VersionOrigin.GENERATED, MarkdownRenderer.render(content, s.language(), used.selection()),
                T0.truncatedTo(ChronoUnit.MILLIS)).withKnowledge(used);
        versions.save(v);
        SpecificationVersion read = versions.find(s.id(), 1).orElseThrow();
        assertThat(read).isEqualTo(v);
        assertThat(read.knowledge().items()).singleElement().extracting(KnowledgeSelection.Selected::contentHash)
                .isEqualTo("h1");
        assertThat(read.contextHash()).isEqualTo(used.sheetHash());
        assertThat(read.markdown()).contains("## Écarts aux ADR").contains("**flux manquant, à créer**");
    }

    /** T113 : une version antérieure à la fiche générale, dont une source porte {@code sheet}, se relit. */
    @Test
    void versionAvecFicheFonctionnelleRelue() {
        Session s = session();
        sessions.save(s, Questionnaire.empty());
        SpecificationContent content = Specs.valid();
        versions.save(new SpecificationVersion(UUID.randomUUID(), s.id(), 1, content, "fp-old", VersionOrigin.GENERATED,
                "md", T0.truncatedTo(ChronoUnit.MILLIS)));
        io.quarkus.narayana.jta.QuarkusTransaction.requiringNew().run(() -> em.createNativeQuery("update specification_version set content = replace(content, '\"kind\":\"NEED_EXCERPT\"',"
                + " '\"kind\":\"PROJECT_CONTEXT\",\"sheet\":\"FUNCTIONAL\"') where session_id = ?1")
                .setParameter(1, s.id().toString()).executeUpdate());
        SpecificationVersion read = versions.find(s.id(), 1).orElseThrow();
        assertThat(read.content().useCases().getFirst().source().kind()).isEqualTo(SourceRef.Kind.PROJECT_CONTEXT);
        assertThat(read.content().useCases().getFirst().source().ref()).isNull();
    }

    @Test
    void suppressionEnCascade() {
        Session s = session();
        sessions.save(s, questionnaire());
        versions.save(new SpecificationVersion(UUID.randomUUID(), s.id(), 1, Specs.valid(), "fp", VersionOrigin.GENERATED,
                "md", T0));
        sessions.delete(s.id());
        assertThat(sessions.find(s.id())).isEmpty();
        assertThat(sessions.questionnaire(s.id())).isEmpty();
        assertThat(versions.list(s.id())).isEmpty();
    }
}
