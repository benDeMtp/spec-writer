package fr.kawamind.application.jira;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.kawamind.domain.consent.ConsentService;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.jira.ConflictDetector;
import fr.kawamind.domain.jira.IssueTrackerException;
import fr.kawamind.domain.jira.IssueType;
import fr.kawamind.domain.jira.LinkedJiraTicket;
import fr.kawamind.domain.jira.IssueTrackerException;
import fr.kawamind.domain.port.SessionRelationRepository;
import fr.kawamind.domain.session.SessionRelation;
import java.util.Optional;
import java.util.UUID;
import fr.kawamind.domain.jira.RequiredField;
import fr.kawamind.domain.jira.RequiredField.Kind;
import fr.kawamind.domain.session.Session;
import fr.kawamind.support.JiraWorld;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** T126 : aperçu et création du ticket unique (FR-036 à FR-038). */
class CreateJiraTicketTest {

    final JiraWorld w = new JiraWorld().configureJira().grant(ConsentService.JIRA);
    PreviewJiraTicket preview;
    CreateJiraTicket create;
    Session session;
    String markdown;

    @BeforeEach
    void setUp() {
        preview = new PreviewJiraTicket(w.versions, w.tickets, w.markup, w.tracker, w.jira);
        create = new CreateJiraTicket(w.tracker, w.jira, w.markup, w.versions, w.tickets, w.clock);
        session = w.generatedSession();
        markdown = w.versions.find(session.id(), 1).orElseThrow().markdown();
        w.tracker.required.put("10001", List.of(
                new RequiredField("summary", "Résumé", Kind.TEXT, List.of()),
                new RequiredField("reporter", "Rapporteur", Kind.UNSUPPORTED, List.of()),
                new RequiredField("customfield_1", "Équipe", Kind.OPTION,
                        List.of(new RequiredField.Option("1", "Alpha"), new RequiredField.Option("2", "Beta")))));
    }

    /** 033 (FR-012) : la story prend le statut de son nouveau ticket ; un échec n'empêche pas la création. */
    @Test
    void laStoryRelitLeStatutDeSonNouveauTicket() {
        java.util.List<java.util.UUID> linked = new java.util.ArrayList<>();
        create.withLinked(id -> {
            linked.add(id);
            throw new IllegalStateException("simulé");
        });
        LinkedJiraTicket t = create.run(session.id(), 1, true, "10001", Map.of("customfield_1", "2"));
        assertThat(linked).containsExactly(session.id());
        assertThat(w.tickets.findBySession(session.id())).contains(t);
    }

    /** 035 (R3) : le ticket créé, relu, devient la référence de la surveillance. */
    @Test
    void laCreationPoseLaReference() {
        create.withReferences(new TicketReferences(w.watches, w.markup, w.clock));
        LinkedJiraTicket t = create.run(session.id(), 1, true, "10001", Map.of("customfield_1", "2"));
        fr.kawamind.domain.jira.TicketWatch ref = w.watches.find(session.id()).orElseThrow();
        assertThat(ref.issueKey()).isEqualTo(t.issueKey());
        assertThat(ref.referenceText()).startsWith("# ").contains(markdown.lines().skip(2).findFirst().orElse(""));
        assertThat(ref.pending()).isFalse();
    }

    @Test
    void apercuStoryParDefautTitreDescriptionEtChampsAFournir() {
        PreviewJiraTicket.Preview p = preview.run(session.id(), 1, null);
        assertThat(p.mode()).isEqualTo(PreviewJiraTicket.Mode.CREATE);
        assertThat(p.projectKey()).isEqualTo("PROJ");
        assertThat(p.issueTypes()).extracting(IssueType::name).containsExactly("Bug", "Story");
        assertThat(p.defaultIssueTypeId()).isEqualTo("10001");
        assertThat(p.issueTypeId()).isEqualTo("10001");
        assertThat(p.summary()).isEqualTo(w.versions.find(session.id(), 1).orElseThrow().content().title());
        assertThat(p.descriptionWiki()).isEqualTo("wiki:" + markdown);
        assertThat(p.requiredFields()).extracting(RequiredField::id).containsExactly("customfield_1");
        assertThat(w.tracker.writes).isEmpty();
    }

    @Test
    void sansStoryLePremierTypeEtTypeChoisi() {
        w.tracker.types.removeIf(t -> t.name().equals("Story"));
        assertThat(preview.run(session.id(), 1, null).defaultIssueTypeId()).isEqualTo("10002");
        w.tracker.types.add(new IssueType("10001", "Story"));
        PreviewJiraTicket.Preview bug = preview.run(session.id(), 1, "10002");
        assertThat(bug.issueTypeId()).isEqualTo("10002");
        assertThat(bug.requiredFields()).isEmpty();
        assertThatThrownBy(() -> preview.run(session.id(), 1, "999")).isInstanceOfSatisfying(DomainException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.VALIDATION_FAILED));
    }

    @Test
    void creationConfirmeeLieeEtEnregistree() {
        LinkedJiraTicket t = create.run(session.id(), 1, true, "10001", Map.of("customfield_1", "2"));
        assertThat(t.issueKey()).isEqualTo("PROJ-101");
        assertThat(t.issueUrl()).isEqualTo("https://jira.example.com/browse/PROJ-101");
        assertThat(t.issueType()).isEqualTo("Story");
        assertThat(t.linkedVersionNumber()).isEqualTo(1);
        assertThat(t.syncState()).isEqualTo(LinkedJiraTicket.SyncState.IN_SYNC);
        assertThat(t.lastPushedAt()).isEqualTo(w.clock.now());
        assertThat(t.lastKnownDescriptionHash()).isEqualTo(ConflictDetector.hash("wiki:" + markdown));
        assertThat(w.tickets.findBySession(session.id())).contains(t);
        assertThat(w.tracker.created.getFirst()).containsEntry("summary", w.versions.find(session.id(), 1).orElseThrow()
                .content().title()).containsEntry("description", "wiki:" + markdown)
                .containsEntry("customfield_1", Map.of("id", "2"));
    }

    /** Relations « relates to » en mémoire (FR-035 de 002). */
    static final class Relations implements SessionRelationRepository {
        final Map<UUID, SessionRelation> saved = new java.util.HashMap<>();

        @Override
        public Optional<SessionRelation> find(UUID sessionId) {
            return Optional.ofNullable(saved.get(sessionId));
        }

        @Override
        public void save(SessionRelation relation) {
            saved.put(relation.sessionId(), relation);
        }
    }

    @Test
    void storyLieeAuTicketFermeApresSaCreation() {
        Relations relations = new Relations();
        relations.save(new SessionRelation(session.id(), "PROJ-7", SessionRelation.Link.PENDING));
        PreviewJiraTicket withLink = new PreviewJiraTicket(w.versions, w.tickets, w.markup, w.tracker, w.jira, relations);
        assertThat(withLink.run(session.id(), 1, null).relatesTo()).isEqualTo("PROJ-7");
        assertThat(preview.run(session.id(), 1, null).relatesTo()).isNull();

        CreateJiraTicket linking = new CreateJiraTicket(w.tracker, w.jira, w.markup, w.versions, w.tickets, w.clock,
                relations);
        LinkedJiraTicket t = linking.run(session.id(), 1, true, "10001", Map.of("customfield_1", "2"));
        assertThat(w.tracker.calls).containsSubsequence("create PROJ 10001", "linkTypes", "link PROJ-101 PROJ-7");
        assertThat(w.tracker.links).containsExactly("Relates PROJ-101 -> PROJ-7");
        assertThat(relations.saved.get(session.id()).link()).isEqualTo(SessionRelation.Link.LINKED);
        assertThat(t.issueKey()).isEqualTo("PROJ-101");
    }

    @Test
    void echecDuLienLaStoryResteCreeeEtLeLienSeReessaie() {
        Relations relations = new Relations();
        relations.save(new SessionRelation(session.id(), "PROJ-7", SessionRelation.Link.PENDING));
        CreateJiraTicket linking = new CreateJiraTicket(w.tracker, w.jira, w.markup, w.versions, w.tickets, w.clock,
                relations);
        w.tracker.linkFailure = IssueTrackerException.Kind.FORBIDDEN;
        LinkedJiraTicket t = linking.run(session.id(), 1, true, "10001", Map.of("customfield_1", "2"));
        assertThat(w.tickets.findBySession(session.id())).contains(t);
        assertThat(relations.saved.get(session.id()).link()).isEqualTo(SessionRelation.Link.FAILED);

        w.tracker.linkFailure = null;
        RetryRelatedLink retry = new RetryRelatedLink(w.tracker, w.jira, w.tickets, relations);
        assertThat(retry.run(session.id()).link()).isEqualTo(SessionRelation.Link.LINKED);
        assertThat(w.tracker.links).containsExactly("Relates PROJ-101 -> PROJ-7");
        // un lien déjà créé n'est pas recréé
        retry.run(session.id());
        assertThat(w.tracker.links).hasSize(1);
    }

    @Test
    void sansConfirmationRienNestCree() {
        assertThatThrownBy(() -> create.run(session.id(), 1, false, "10001", Map.of("customfield_1", "2")))
                .isInstanceOfSatisfying(DomainException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.VALIDATION_FAILED));
        assertThat(w.tracker.calls).isEmpty();
    }

    @Test
    void champObligatoireManquantOuInvalide() {
        assertThatThrownBy(() -> create.run(session.id(), 1, true, "10001", Map.of()))
                .isInstanceOfSatisfying(DomainException.class, e -> {
                    assertThat(e.code()).isEqualTo(ErrorCode.VALIDATION_FAILED);
                    assertThat(e.userMessage()).contains("Équipe");
                });
        assertThatThrownBy(() -> create.run(session.id(), 1, true, "10001", Map.of("customfield_1", "9")))
                .isInstanceOf(DomainException.class);
        assertThat(w.tracker.writes).isEmpty();
    }

    @Test
    void sessionDejaLiee() {
        w.link(session, "PROJ-7", "wiki:d");
        assertThatThrownBy(() -> create.run(session.id(), 1, true, "10001", Map.of("customfield_1", "1")))
                .isInstanceOfSatisfying(DomainException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.ALREADY_LINKED));
        assertThat(w.tracker.writes).isEmpty();
        assertThat(preview.run(session.id(), 1, null).mode()).isEqualTo(PreviewJiraTicket.Mode.UPDATE);
    }

    @Test
    void refusDeJiraAvecSaCauseEtSpecificationIntacte() {
        w.tracker.createFailure = new IssueTrackerException(IssueTrackerException.Kind.REJECTED, "refus", null,
                List.of("components : Composant inconnu"));
        assertThatThrownBy(() -> create.run(session.id(), 1, true, "10001", Map.of("customfield_1", "1")))
                .isInstanceOfSatisfying(DomainException.class, e -> {
                    assertThat(e.code()).isEqualTo(ErrorCode.JIRA_REJECTED);
                    assertThat(e.userMessage()).contains("Composant inconnu");
                });
        assertThat(w.tickets.all()).isEmpty();
        assertThat(w.versions.list(session.id())).hasSize(1);
    }

    @Test
    void sansConsentementRienNestAppele() {
        JiraWorld bare = new JiraWorld().configureJira();
        Session s = bare.generatedSession();
        CreateJiraTicket c = new CreateJiraTicket(bare.tracker, bare.jira, bare.markup, bare.versions,
                bare.tickets, bare.clock);
        PreviewJiraTicket p = new PreviewJiraTicket(bare.versions, bare.tickets, bare.markup, bare.tracker, bare.jira);
        assertThatThrownBy(() -> c.run(s.id(), 1, true, "10001", Map.of())).isInstanceOfSatisfying(DomainException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.CONSENT_REQUIRED));
        assertThatThrownBy(() -> p.run(s.id(), 1, null)).isInstanceOfSatisfying(DomainException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.CONSENT_REQUIRED));
        assertThat(bare.tracker.calls).isEmpty();
    }

    @Test
    void sessionOuVersionAbsente() {
        assertThatThrownBy(() -> create.run(UUID.randomUUID(), 1, true, "10001", Map.of())).isInstanceOfSatisfying(
                DomainException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
        assertThatThrownBy(() -> create.run(session.id(), 4, true, "10001", Map.of())).isInstanceOfSatisfying(
                DomainException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
    }

    // 024 (US1, research R3) : le label de reconnaissance est posé sur la story créée

    CreateJiraTicket labelled() {
        return new CreateJiraTicket(w.tracker, w.jira, w.markup, w.versions, w.tickets, w.clock,
                CreateJiraTicket.NO_RELATIONS, new JiraLabelling(w.jiraLabels, w.ticketLabels, w.tracker));
    }

    @Test
    void laStoryCreeePorteLeLabelDuProjet() {
        w.jiraLabels.save(session.projectId(), fr.kawamind.domain.jira.JiraLabel.of("spec-writer"), w.clock.now());
        CreateJiraTicket.Created c = labelled().create(session.id(), 1, true, "10001", Map.of("customfield_1", "2"));
        assertThat(w.tracker.created.getLast().get("labels")).isEqualTo(List.of("spec-writer"));
        assertThat(c.labelWarning()).isNull();
        assertThat(w.ticketLabels.has(session.projectId(), c.ticket().issueKey(), "spec-writer")).isTrue();
    }

    @Test
    void sansLabelRegleAucunLabel() {
        labelled().create(session.id(), 1, true, "10001", Map.of("customfield_1", "2"));
        assertThat(w.tracker.created.getLast()).doesNotContainKey("labels");
    }

    @Test
    void unChampDesLabelsAbsentDeLEcranDonneUneCreationPuisUnAjout() {
        w.jiraLabels.save(session.projectId(), fr.kawamind.domain.jira.JiraLabel.of("spec-writer"), w.clock.now());
        w.tracker.rejectLabelsOnCreate = true;
        CreateJiraTicket.Created c = labelled().create(session.id(), 1, true, "10001", Map.of("customfield_1", "2"));
        assertThat(w.tracker.calls).containsSubsequence("create PROJ 10001", "create PROJ 10001",
                "label " + c.ticket().issueKey() + " spec-writer");
        assertThat(c.labelWarning()).isNull();

        w.tickets.delete(session.id());
        w.tracker.labelFailure = IssueTrackerException.Kind.REJECTED;
        CreateJiraTicket.Created refused = labelled().create(session.id(), 1, true, "10001", Map.of("customfield_1", "2"));
        assertThat(refused.ticket()).isNotNull();
        assertThat(refused.labelWarning()).startsWith("Le label spec-writer n'a pas pu être posé sur "
                + refused.ticket().issueKey() + " : labels : Le champ n'est pas sur l'écran.");
    }
}
