package fr.kawamind.application.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.kawamind.application.session.ChangeStatus;
import fr.kawamind.domain.agent.AgentAccess;
import fr.kawamind.domain.agent.AgentOperation;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.knowledge.AdrStatus;
import fr.kawamind.domain.knowledge.ArchElement;
import fr.kawamind.domain.knowledge.ArchRelation;
import fr.kawamind.domain.knowledge.ArchScope;
import fr.kawamind.domain.knowledge.ArchitectureModel;
import fr.kawamind.domain.knowledge.KnowledgeItem;
import fr.kawamind.domain.knowledge.KnowledgeKind;
import fr.kawamind.domain.knowledge.KnowledgeSelection;
import fr.kawamind.domain.project.Project;
import fr.kawamind.domain.project.ProjectContext;
import fr.kawamind.domain.session.ImplementationStatus;
import fr.kawamind.domain.session.Session;
import fr.kawamind.domain.specification.SpecificationVersion;
import fr.kawamind.domain.specification.Specs;
import fr.kawamind.domain.specification.VersionOrigin;
import fr.kawamind.support.InMemoryAgentAccess;
import fr.kawamind.support.InMemoryKnowledgeIndex;
import fr.kawamind.support.JiraWorld;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** T050 (cas d'usage) : features à implémenter, contenu et connaissance, transitions d'un agent, journal. */
class AgentFeaturesTest {

    static final String ADR = "http://docs/facturation/adr/adr-005.html";
    static final Instant T = Instant.parse("2026-11-04T08:00:00Z");

    final JiraWorld w = new JiraWorld();
    final InMemoryAgentAccess access = new InMemoryAgentAccess();
    final InMemoryKnowledgeIndex index = new InMemoryKnowledgeIndex();
    final AgentJournal journal = new AgentJournal(access, w.clock, w.ids);
    final ChangeStatus user = new ChangeStatus(w.sessions, w.clock);
    ListFeatures list;
    GetFeature get;
    AgentChangeStatus status;
    Session ready;
    Session draft;

    @BeforeEach
    void setUp() {
        list = new ListFeatures(w.projects, w.sessions, w.versions, journal);
        get = new GetFeature(w.sessions, w.versions, w.tickets, new FeatureKnowledge(w.projects, index), journal);
        status = new AgentChangeStatus(w.sessions, w.clock, journal);
        ready = w.generatedSession();
        user.run(ready.id(), ImplementationStatus.READY, false);
        draft = w.generatedSession();
        w.link(ready, "PROJ-9", "d");
    }

    /** 032 : une story prête sans version est listée, sous son nom, et se lit par get_feature (026, R9). */
    @Test
    void seulesLesFeaturesPretesOuEnCoursMemeSansVersion() {
        Session readyWithoutVersion = w.generatedSession();
        w.versions.delete(readyWithoutVersion.id(), 1);
        user.run(readyWithoutVersion.id(), ImplementationStatus.READY, false);
        List<ListFeatures.Feature> features = list.run("Claude Code", Project.DEFAULT_ID);
        assertThat(features).extracting(ListFeatures.Feature::id)
                .containsExactlyInAnyOrder(ready.id().toString(), readyWithoutVersion.id().toString());
        ListFeatures.Feature written = features.stream().filter(f -> f.id().equals(ready.id().toString())).findFirst().orElseThrow();
        assertThat(written.latestVersion()).isEqualTo(1);
        assertThat(written.written()).isTrue();
        ListFeatures.Feature unwritten = features.stream().filter(f -> f.id().equals(readyWithoutVersion.id().toString()))
                .findFirst().orElseThrow();
        assertThat(unwritten.latestVersion()).isZero();
        assertThat(unwritten.written()).isFalse();
        assertThat(unwritten.title()).isEqualTo(w.sessions.find(readyWithoutVersion.id()).orElseThrow().name());
        assertThat(unwritten.status()).isEqualTo(ImplementationStatus.READY);
        assertThat(access.entries).extracting(AgentAccess::operation).containsExactly(AgentOperation.LIST_FEATURES);
        assertThat(access.entries.getFirst().agentName()).isEqualTo("Claude Code");
    }

    /** 026 (R9) : une story sans version se lit, avec son texte, jamais une erreur. */
    @Test
    void uneStorySansVersionRendSonTexte() {
        Session readyWithoutVersion = w.generatedSession();
        w.versions.delete(readyWithoutVersion.id(), 1);
        user.run(readyWithoutVersion.id(), ImplementationStatus.READY, false);
        GetFeature.FeatureContent content = get.run("Claude Code", readyWithoutVersion.id());
        assertThat(content.written()).isFalse();
        assertThat(content.version()).isZero();
        assertThat(content.markdown()).isEqualTo(readyWithoutVersion.need().text());
        assertThat(content.title()).isEqualTo(readyWithoutVersion.name());
        assertThat(content.tasks()).isEmpty();
        assertThat(get.run("Claude Code", ready.id()).written()).isTrue();
    }

    /** T040 (037, US5) : le texte retouché d'un ticket est servi à l'agent, avec ses changements pas encore envoyés. */
    @Test
    void texteRetoucheEtChangementsLocaux() {
        JiraWorld jw = new JiraWorld().configureJira().grant(fr.kawamind.domain.consent.ConsentService.JIRA);
        jw.tracker.issues.put("PAY-4", new fr.kawamind.domain.jira.JiraIssue("PAY-4", "Paiement en ligne",
                "wiki:Les clients doivent pouvoir payer leur panier en ligne par carte bancaire.", JiraWorld.JIRA_T0));
        Session story = new fr.kawamind.application.jira.ImportJiraIssue(jw.tracker, jw.jira, jw.markup, jw.llm,
                jw.policy, jw.sessions, jw.projects, jw.versions, jw.tickets, jw.clock, jw.ids).asIs("PAY-4").session();
        new ChangeStatus(jw.sessions, jw.clock).run(story.id(), ImplementationStatus.READY, false);
        GetFeature reader = new GetFeature(jw.sessions, jw.versions, jw.tickets,
                new FeatureKnowledge(jw.projects, index), new AgentJournal(access, jw.clock, jw.ids));
        assertThat(reader.run("Claude Code", story.id()).localChanges()).isFalse();

        String edited = "Les clients paient leur panier en ligne par carte bancaire ou par virement immédiat.";
        new fr.kawamind.application.jira.TicketTextEditing(jw.sessions, jw.versions, jw.tickets, jw.textEdits,
                jw.clock, jw.ids).apply(story.id(), edited, fr.kawamind.domain.jira.TicketTextEdit.Origin.MANUAL, null,
                null);
        GetFeature.FeatureContent content = reader.run("Claude Code", story.id());
        assertThat(content.written()).isFalse();
        assertThat(content.markdown()).isEqualTo(edited);
        assertThat(content.localChanges()).isTrue();
        // une feature rédigée n'a pas de texte de ticket en attente
        assertThat(get.run("Claude Code", ready.id()).localChanges()).isFalse();
    }

    /** 030 (R12) : la nature de la story est donnée à l'agent. */
    @Test
    void laNatureEstDonneeALAgent() {
        assertThat(get.run("Claude Code", ready.id()).nature()).isEqualTo(fr.kawamind.domain.session.StoryNature.FUNCTIONAL);
        w.sessions.save(w.sessions.find(ready.id()).orElseThrow()
                .withNature(fr.kawamind.domain.session.StoryNature.TECHNICAL, T), fr.kawamind.domain.question.Questionnaire.empty());
        assertThat(get.run("Claude Code", ready.id()).nature()).isEqualTo(fr.kawamind.domain.session.StoryNature.TECHNICAL);
    }

    /** 031 (FR-008) : le sprint en cours du ticket lié est donné à l'agent. */
    @Test
    void leSprintEnCoursEstDonneALAgent() {
        assertThat(get.run("Claude Code", ready.id()).sprint()).isNull();
        fr.kawamind.support.InMemoryProjectSprints sprints = new fr.kawamind.support.InMemoryProjectSprints();
        sprints.replace(ready.projectId(), new fr.kawamind.domain.sprint.SprintSnapshot(
                fr.kawamind.domain.sprint.SprintOutcome.AVAILABLE,
                List.of(new fr.kawamind.domain.sprint.Sprint(412, 7, "Sprint 48", null, null)),
                java.util.Map.of(412L, java.util.Set.of("PROJ-9")), T));
        get.withSprints(sprints);
        assertThat(get.run("Claude Code", ready.id()).sprint()).isEqualTo("Sprint 48");
    }

    /** 033 (FR-003) : get_feature relit le statut du ticket dans Jira avant de servir la feature. */
    @Test
    void leStatutDuTicketEstRelu() {
        StatusFromJira jira = new StatusFromJira();
        get.withStatuses(new fr.kawamind.application.session.ReconcileStoryStatuses(w.sessions, w.tickets, index,
                new fr.kawamind.support.InMemoryStatusMappings(), new fr.kawamind.support.InMemoryTrackerStatuses(),
                jira, w.clock));
        jira.name = "En revue";
        jira.category = "indeterminate";
        GetFeature.FeatureContent content = get.run("Claude Code", ready.id());
        assertThat(content.status()).isEqualTo(ImplementationStatus.IN_PROGRESS);
        assertThat(content.trackerStatus()).isEqualTo("En revue");

        jira.name = "Terminé";
        jira.category = "done";
        assertThatThrownBy(() -> get.run("Claude Code", ready.id())).isInstanceOfSatisfying(DomainException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
    }

    /** 033 (T025) : set_feature_status sur une feature liée fait la transition dans Jira. */
    @Test
    void lAgentChangeLeStatutDansJira() {
        fr.kawamind.support.MovingStoryTracker jira = new fr.kawamind.support.MovingStoryTracker();
        fr.kawamind.support.InMemoryStatusMappings mappings = new fr.kawamind.support.InMemoryStatusMappings();
        fr.kawamind.application.session.ReconcileStoryStatuses reconcile =
                new fr.kawamind.application.session.ReconcileStoryStatuses(w.sessions, w.tickets, index, mappings,
                        new fr.kawamind.support.InMemoryTrackerStatuses(), jira, w.clock);
        status.withStories(new fr.kawamind.application.session.StoryStatuses(w.sessions, w.tickets, mappings, jira,
                reconcile, w.clock));
        jira.result = new fr.kawamind.domain.session.TrackerStatus("PROJ-9", "En cours", "indeterminate", T);
        AgentChangeStatus.Changed changed = status.run("Cursor", ready.id(), ImplementationStatus.IN_PROGRESS);
        assertThat(changed.status()).isEqualTo(ImplementationStatus.IN_PROGRESS);
        assertThat(changed.story()).isNull();
        assertThat(jira.moves).containsExactly("PROJ-9 IN_PROGRESS");
        assertThat(access.entries).anyMatch(e -> e.operation() == AgentOperation.SET_STATUS);

        jira.failure = new DomainException(ErrorCode.JIRA_REFUSED);
        assertThatThrownBy(() -> status.run("Cursor", ready.id(), ImplementationStatus.IMPLEMENTED))
                .isInstanceOfSatisfying(DomainException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.JIRA_REFUSED));
        assertThat(w.sessions.implementation(ready.id()).orElseThrow().status()).isEqualTo(ImplementationStatus.IN_PROGRESS);
    }

    @Test
    void sansTicketLieAucunStatutJira() {
        Session local = w.generatedSession();
        user.run(local.id(), ImplementationStatus.READY, false);
        assertThat(get.run("Claude Code", local.id()).trackerStatus()).isNull();
    }

    /** Ticket Jira simulé : son statut courant. */
    static final class StatusFromJira implements fr.kawamind.domain.port.StoryTracker {
        String name;
        String category;

        @Override
        public fr.kawamind.domain.session.TrackerStatus read(java.util.UUID projectId, String issueKey) {
            return new fr.kawamind.domain.session.TrackerStatus(issueKey, name, category, T);
        }

        @Override
        public fr.kawamind.domain.session.TrackerStatus move(java.util.UUID projectId, String issueKey,
                ImplementationStatus target, fr.kawamind.domain.session.StatusMapping mapping) {
            throw new UnsupportedOperationException();
        }
    }

    @Test
    void contenuIdentiqueALExportAvecLaConnaissanceEnregistree() {
        w.projects.save(w.projects.find(Project.DEFAULT_ID).orElseThrow()
                .withContext(ProjectContext.edited("Fiche générale : les avoirs passent par Kafka.", T)));
        index.save(KnowledgeItem.adr(Project.DEFAULT_ID, ADR, 0, "ADR-005 Avoirs asynchrones", "Décision : Kafka. " + "x".repeat(800),
                AdrStatus.Statement.of(AdrStatus.ACCEPTED, null), T, T), null, null);
        // comme l'index réel, les éléments sont des entrées de l'index et les relations le modèle
        index.save(KnowledgeItem.archElement(Project.DEFAULT_ID,
                new ArchElement("Avoirs", ArchElement.Type.CONTAINER, ArchScope.PROJECT, false, "Avoirs", "Java"), T, T),
                null, null);
        index.replaceArchitecture(Project.DEFAULT_ID, new ArchitectureModel(List.of(),
                List.of(new ArchRelation("Avoirs", "Comptabilité", "publie les avoirs", "Kafka")), List.of()));
        KnowledgeSelection selection = new KnowledgeSelection("h",
                List.of(new KnowledgeSelection.Selected(KnowledgeKind.ADR, ADR, 0, "c")),
                List.of(new KnowledgeSelection.ImpactedModule("Avoirs", ArchScope.PROJECT)),
                List.of(new ArchitectureModel.Exchange("Avoirs", "Référentiel", ArchitectureModel.Exchange.Kind.MISSING, null)),
                List.of());
        SpecificationVersion v2 = new SpecificationVersion(w.ids.next(), ready.id(), 2, Specs.valid(), "fp2",
                VersionOrigin.AI_EDIT, "# Version deux\n", T, null, null, selection);
        w.versions.save(v2);

        GetFeature.FeatureContent content = get.run("Claude Code", ready.id());
        assertThat(content.version()).isEqualTo(2);
        assertThat(content.markdown()).isEqualTo(v2.markdown());
        assertThat(content.jiraIssueKey()).isEqualTo("PROJ-9");
        assertThat(content.knowledge().generalContext()).contains("Kafka");
        assertThat(content.knowledge().adrs()).singleElement().satisfies(a -> {
            assertThat(a.ref()).isEqualTo(ADR);
            assertThat(a.url()).isEqualTo(ADR);
            assertThat(a.status()).isEqualTo("ACCEPTED");
            assertThat(a.excerpt()).hasSize(600);
        });
        assertThat(content.knowledge().modules()).singleElement().satisfies(m -> {
            assertThat(m.type()).isEqualTo("CONTAINER");
            assertThat(m.scope()).isEqualTo(ArchScope.PROJECT);
            assertThat(m.relations()).extracting(FeatureKnowledge.Relation::to).containsExactly("Comptabilité", "Référentiel");
            assertThat(m.relations().get(1).description()).isEqualTo("flux manquant, à créer");
        });
        assertThat(access.entries).singleElement().satisfies(e -> {
            assertThat(e.operation()).isEqualTo(AgentOperation.GET_FEATURE);
            assertThat(e.sessionId()).isEqualTo(ready.id());
        });
    }

    /** 022 (US2, research R5) : type et parent du ticket lié à la feature, lus dans l'index. */
    @Test
    void leTicketDeLaFeatureDitSonTypeEtSonParent() {
        fr.kawamind.support.InMemoryTicketLinks links = new fr.kawamind.support.InMemoryTicketLinks();
        GetFeature indexed = new GetFeature(w.sessions, w.versions, w.tickets, new FeatureKnowledge(w.projects, index),
                journal, null, index, links);
        // hors de l'index : la clé seule
        GetFeature.JiraTicket unknown = indexed.run("Claude Code", ready.id()).jiraTicket();
        assertThat(unknown).isEqualTo(new GetFeature.JiraTicket("PROJ-9", null, null));

        index.save(KnowledgeItem.ticket(ready.projectId(), "PROJ-9", "Accès Halo", "", "À faire", "new",
                "Sous-Tâche (AGILE)", T, T), null, null);
        links.replace(ready.projectId(), "PROJ-9", List.of(fr.kawamind.domain.jira.TicketLink.parent("PROJ-1"),
                fr.kawamind.domain.jira.TicketLink.link("Lier", fr.kawamind.domain.jira.TicketLink.Direction.OUTWARD,
                        "lie", "PROJ-4")));
        GetFeature.FeatureContent content = indexed.run("Claude Code", ready.id());
        assertThat(content.jiraTicket()).isEqualTo(new GetFeature.JiraTicket("PROJ-9", "Sous-Tâche (AGILE)", "PROJ-1"));
        assertThat(content.jiraIssueKey()).isEqualTo("PROJ-9");

        // une story : pas de parent
        links.replace(ready.projectId(), "PROJ-9", List.of());
        assertThat(indexed.run("Claude Code", ready.id()).jiraTicket().parentKey()).isNull();

        // sans ticket lié : pas de ticket
        Session alone = w.generatedSession();
        user.run(alone.id(), ImplementationStatus.READY, false);
        assertThat(indexed.run("Claude Code", alone.id()).jiraTicket()).isNull();
    }

    @Test
    void transitionsDeLAgentConsigneesEtFeatureImplementeeIntrouvable() {
        assertThat(status.run("Cursor", ready.id(), ImplementationStatus.IN_PROGRESS).status()).isEqualTo(ImplementationStatus.IN_PROGRESS);
        assertThatThrownBy(() -> status.run("Cursor", ready.id(), ImplementationStatus.READY)).isInstanceOfSatisfying(
                DomainException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.TRANSITION_NOT_ALLOWED));
        status.run("Cursor", ready.id(), ImplementationStatus.IMPLEMENTED);
        assertThatThrownBy(() -> status.run("Cursor", ready.id(), ImplementationStatus.IN_PROGRESS)).isInstanceOfSatisfying(
                DomainException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.TRANSITION_NOT_ALLOWED));
        assertThatThrownBy(() -> status.run("Cursor", draft.id(), ImplementationStatus.IN_PROGRESS)).isInstanceOfSatisfying(
                DomainException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.TRANSITION_NOT_ALLOWED));
        assertThatThrownBy(() -> get.run("Cursor", ready.id())).isInstanceOfSatisfying(DomainException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
        assertThat(access.entries).extracting(AgentAccess::oldStatus, AgentAccess::newStatus).containsExactly(
                org.assertj.core.groups.Tuple.tuple(ImplementationStatus.READY, ImplementationStatus.IN_PROGRESS),
                org.assertj.core.groups.Tuple.tuple(ImplementationStatus.IN_PROGRESS, ImplementationStatus.IMPLEMENTED));
        // l'utilisateur peut rétablir le statut précédent
        assertThat(user.run(ready.id(), ImplementationStatus.IN_PROGRESS, true).status()).isEqualTo(ImplementationStatus.IN_PROGRESS);
    }

    @Test
    void nomAnnonceNettoyeEtTronque() {
        assertThat(AgentAccess.agentName(null)).isEqualTo(AgentAccess.UNKNOWN);
        assertThat(AgentAccess.agentName("  ")).isEqualTo(AgentAccess.UNKNOWN);
        assertThat(AgentAccess.agentName("a\nb\u0007c")).isEqualTo("a b c");
        assertThat(AgentAccess.agentName("x".repeat(200))).hasSize(80);
    }

    @Test
    void activationRegenerationEtPurgeAuDemarrage() {
        ManageAgentAccess manage = new ManageAgentAccess(access, access, w.clock);
        assertThatThrownBy(manage::regenerate).isInstanceOf(DomainException.class);
        manage.setEnabled(true);
        manage.regenerate();
        manage.setEnabled(false);
        assertThat(access.endpointCalls).containsExactly("publish", "regenerate", "withdraw");

        access.record(new AgentAccess(w.ids.next(), w.clock.now().minus(java.time.Duration.ofDays(91)), "vieux",
                AgentOperation.LIST_PROJECTS, null, null, null, null));
        access.record(new AgentAccess(w.ids.next(), w.clock.now().minus(java.time.Duration.ofDays(89)), "récent",
                AgentOperation.LIST_PROJECTS, null, null, null, null));
        manage.startup();
        assertThat(access.entries).extracting(AgentAccess::agentName).containsExactly("récent");
        assertThat(access.endpointCalls).hasSize(3);
        access.enabled = true;
        manage.startup();
        assertThat(access.endpointCalls).last().isEqualTo("publish");
        assertThat(manage.log(0).total()).isEqualTo(1);
    }

    @Test
    void uneFeatureSansTachesImplementeeFaitAvancerSaStory() {
        // 023 (US4, FR-016) : sans tâches, la feature déclarée implémentée passe sa story au statut d'arrivée
        fr.kawamind.support.TaskWorld tw = new fr.kawamind.support.TaskWorld();
        AgentJournal j = new AgentJournal(access, tw.clock, tw.ids);
        AgentChangeStatus follow = new AgentChangeStatus(tw.sessions, tw.clock, j, tw.tasks,
                new fr.kawamind.application.task.StoryFollow(tw.desk, new fr.kawamind.application.task.TaskJira(tw.tracker)));
        Session s = tw.linkedSession();
        new ChangeStatus(tw.sessions, tw.clock).run(s.id(), ImplementationStatus.READY, false);
        tw.tracker.tracked.put("FACT-120", new fr.kawamind.domain.jira.TrackedIssue("FACT-120", "Story", "", "En Cours",
                "indeterminate", "Story", T, List.of()));
        tw.tracker.workflows.put("FACT-120", List.of(
                new fr.kawamind.domain.jira.Transition("31", "Réaliser", "indeterminate", "Réalisée"),
                new fr.kawamind.domain.jira.Transition("61", "Fermer", "done", "Fermée")));

        // sans réglage : la story n'est pas touchée
        assertThat(follow.run("Claude Code", s.id(), ImplementationStatus.IN_PROGRESS).story()).isNull();
        AgentChangeStatus.Changed skipped = follow.run("Claude Code", s.id(), ImplementationStatus.IMPLEMENTED);
        assertThat(skipped.story().status()).isEqualTo(fr.kawamind.application.task.StoryMove.Outcome.SKIPPED);
        assertThat(tw.tracker.calls).noneMatch(c -> c.startsWith("transition FACT-120"));

        // avec réglage : la story passe à « Réalisée »
        Session other = tw.linkedSession();
        new ChangeStatus(tw.sessions, tw.clock).run(other.id(), ImplementationStatus.READY, false);
        tw.workflows.save(other.projectId(),
                fr.kawamind.domain.task.TaskWorkflow.of("Réalisée", List.of("En cours de test")), tw.clock.now());
        follow.run("Claude Code", other.id(), ImplementationStatus.IN_PROGRESS);
        AgentChangeStatus.Changed moved = follow.run("Claude Code", other.id(), ImplementationStatus.IMPLEMENTED);
        assertThat(moved.story()).isEqualTo(new fr.kawamind.application.task.StoryMove("FACT-120",
                fr.kawamind.application.task.StoryMove.Outcome.MOVED, "Réalisée", null));
        assertThat(tw.tracker.tracked.get("FACT-120").status()).isEqualTo("Réalisée");
    }

    @Test
    void uneFeatureSansTachesCommenceeFaitPasserSaStoryEnCours() {
        // comme la prise d'une première tâche (023, US4) : la story « à faire » passe en cours
        fr.kawamind.support.TaskWorld tw = new fr.kawamind.support.TaskWorld();
        AgentJournal j = new AgentJournal(access, tw.clock, tw.ids);
        AgentChangeStatus follow = new AgentChangeStatus(tw.sessions, tw.clock, j, tw.tasks,
                new fr.kawamind.application.task.StoryFollow(tw.desk, new fr.kawamind.application.task.TaskJira(tw.tracker)));
        Session s = tw.linkedSession();
        new ChangeStatus(tw.sessions, tw.clock).run(s.id(), ImplementationStatus.READY, false);
        tw.tracker.tracked.put("FACT-120", new fr.kawamind.domain.jira.TrackedIssue("FACT-120", "Story", "", "Prête",
                "new", "Story", T, List.of()));
        tw.tracker.workflows.put("FACT-120", List.of(
                new fr.kawamind.domain.jira.Transition("21", "Démarrer", "indeterminate", "En Cours"),
                new fr.kawamind.domain.jira.Transition("61", "Fermer", "done", "Fermée")));

        AgentChangeStatus.Changed started = follow.run("Claude Code", s.id(), ImplementationStatus.IN_PROGRESS);
        assertThat(started.story()).isEqualTo(new fr.kawamind.application.task.StoryMove("FACT-120",
                fr.kawamind.application.task.StoryMove.Outcome.MOVED, "En Cours", null));
        assertThat(tw.tracker.tracked.get("FACT-120").status()).isEqualTo("En Cours");
        // déjà en cours : rien ne bouge
        assertThat(follow.run("Claude Code", s.id(), ImplementationStatus.IN_PROGRESS).story()).isNull();
    }

    @Test
    void uneFeatureDontLaStoryNAPasLeLabelNEstPasServie() {
        // 024 (US3, FR-011) : sur un projet qui a un label, la story doit le porter
        fr.kawamind.application.jira.JiraScope scope = new fr.kawamind.application.jira.JiraScope(w.jiraLabels,
                w.ticketLabels, w.tickets, w.sessions);
        ListFeatures scoped = new ListFeatures(w.projects, w.sessions, w.versions, journal, scope);
        GetFeature scopedGet = new GetFeature(w.sessions, w.versions, w.tickets, new FeatureKnowledge(w.projects, index),
                journal, null, null, null, scope);
        AgentChangeStatus scopedStatus = new AgentChangeStatus(w.sessions, w.clock, journal, null, null, scope);
        assertThat(scoped.run("Claude Code", Project.DEFAULT_ID)).extracting(ListFeatures.Feature::id)
                .containsExactly(ready.id().toString());

        w.jiraLabels.save(Project.DEFAULT_ID, fr.kawamind.domain.jira.JiraLabel.of("spec-writer"), T);
        assertThat(scoped.run("Claude Code", Project.DEFAULT_ID)).isEmpty();
        assertThatThrownBy(() -> scopedGet.run("Claude Code", ready.id())).isInstanceOfSatisfying(DomainException.class,
                e -> {
                    assertThat(e.code()).isEqualTo(ErrorCode.NOT_IN_JIRA_SCOPE);
                    assertThat(e.userMessage()).contains("PROJ-9").contains("label spec-writer");
                });
        assertThatThrownBy(() -> scopedStatus.run("Cursor", ready.id(), ImplementationStatus.IN_PROGRESS))
                .isInstanceOfSatisfying(DomainException.class,
                        e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_IN_JIRA_SCOPE));

        w.ticketLabels.add(Project.DEFAULT_ID, "PROJ-9", "spec-writer");
        assertThat(scoped.run("Claude Code", Project.DEFAULT_ID)).extracting(ListFeatures.Feature::id)
                .containsExactly(ready.id().toString());
        assertThat(scopedGet.run("Claude Code", ready.id()).id()).isEqualTo(ready.id().toString());
    }
}
