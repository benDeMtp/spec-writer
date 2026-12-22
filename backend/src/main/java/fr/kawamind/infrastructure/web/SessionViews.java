package fr.kawamind.infrastructure.web;

import fr.kawamind.domain.knowledge.ArchitectureModel;
import fr.kawamind.domain.knowledge.KnowledgeSelection;
import fr.kawamind.domain.interview.PendingPoints;
import fr.kawamind.domain.specification.OpenQuestion;
import fr.kawamind.domain.specification.SourceDeviation;
import fr.kawamind.domain.specification.SpecificationContent;
import fr.kawamind.domain.specification.UserStory;
import java.util.Map;
import fr.kawamind.application.session.ConcludeQuestionnaire;
import fr.kawamind.application.session.ManageSessions;
import fr.kawamind.application.session.SessionSnapshot;
import fr.kawamind.application.specification.ProposalStore;
import fr.kawamind.domain.jira.LinkedJiraTicket;
import fr.kawamind.domain.question.Question;
import fr.kawamind.domain.question.QuestionState;
import fr.kawamind.domain.question.Questionnaire;
import fr.kawamind.domain.scenario.AcceptanceScenario;
import fr.kawamind.domain.session.Implementation;
import fr.kawamind.domain.session.ImplementationStatus;
import fr.kawamind.domain.session.Session;
import fr.kawamind.domain.session.SessionRelation;
import fr.kawamind.domain.session.SessionListing;
import fr.kawamind.domain.session.StoryProgress;
import fr.kawamind.domain.specification.Assumption;
import fr.kawamind.domain.specification.Requirement;
import fr.kawamind.domain.specification.SpecificationVersion;
import fr.kawamind.domain.specification.UseCase;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Représentations JSON des sessions et versions (contracts/openapi.yaml). */
final class SessionViews {

    record Progress(int answered, int skipped, int total) {
    }

    record QuestionView(UUID id, String theme, String label, String rationale, List<String> suggestions,
            String defaultValue, QuestionState state, String answer) {
    }

    /**
     * {@code pending} : points à traiter de la dernière version (021, FR-025) ; nul sans version lisible.
     * {@code written} : la story a au moins une version (026, R2). {@code stage} et {@code nextAction} :
     * où en est la story et ce qu'il reste à faire ; {@code lastActivityAt} : dernière modification ou
     * dernière version (027, data-model.md).
     */
    record SessionSummary(UUID id, String name, String state, Instant updatedAt, Integer latestVersion,
            String jiraKey, boolean readable, String implementationStatus, PendingPoints pending, boolean written,
            String stage, String nextAction, Instant lastActivityAt, String nature,
            fr.kawamind.domain.sprint.SprintRef sprint, boolean reviewable) {

        /** 031 (R7) : la story liée à un ticket d'un sprint actif porte ce sprint. */
        SessionSummary withSprint(fr.kawamind.domain.sprint.SprintRef active) {
            return new SessionSummary(id, name, state, updatedAt, latestVersion, jiraKey, readable,
                    implementationStatus, pending, written, stage, nextAction, lastActivityAt, nature, active,
                    reviewable);
        }
    }

    /** Statut d'implémentation (FR-026) ; {@code evolvedFromSessionId} : spécification d'origine d'une évolution. */
    /**
     * 033 : {@code tracker} : statut du ticket lié dans Jira, nul pour une story non liée ;
     * {@code trackerLinked} : le projet est relié à Jira (R6) ; {@code linked} : la story a un ticket,
     * même si son statut n'a pas encore pu être lu.
     */
    record ImplementationView(String status, Instant implementedAt, UUID evolvedFromSessionId, TrackerView tracker,
            boolean trackerLinked, boolean linked) {

        static ImplementationView of(Implementation i) {
            return new ImplementationView(i.status().name(), i.implementedAt(), i.evolvedFrom(), null, false, false);
        }

        static ImplementationView of(Implementation i, java.util.Optional<fr.kawamind.domain.session.TrackerStatus> tracker,
                boolean stale, boolean trackerLinked, boolean linked) {
            return new ImplementationView(i.status().name(), i.implementedAt(), i.evolvedFrom(),
                    tracker.map(t -> new TrackerView(t.issueKey(), t.name(), t.category(), t.readAt(), stale)).orElse(null),
                    trackerLinked, linked);
        }
    }

    /** Statut du ticket lié (033) ; {@code stale} : la dernière relecture dans Jira a échoué. */
    record TrackerView(String issueKey, String status, String category, Instant readAt, boolean stale) {
    }

    record RevisionView(List<String> removed, List<String> added) {
    }

    /** {@code relatesTo} et {@code relatesToLink} : ticket fermé lié par « relates to » et état du lien (FR-035 de 002). */
    /** {@code labelWarning} : label de reconnaissance non posé à la création (024), nul sinon. */
    record LinkedTicketView(String issueKey, String issueUrl, String syncState, int linkedVersionNumber, String relatesTo,
            String relatesToLink, String labelWarning) {
    }

    record SessionDetail(UUID id, UUID projectId, String name, String state, Instant updatedAt, Integer latestVersion,
            String jiraKey, LinkedTicketView linkedTicket, String origin, String need, String language, Progress progress, List<QuestionView> currentBatch,
            List<QuestionView> answeredQuestions, List<String> warnings, RevisionView revision,
            ImplementationView implementation, String lostJiraIssueKey, boolean written, String ticketText,
            boolean ticketChanged, String nature) {

        /** 033 : la vue du statut complétée par le statut du ticket lié. */
        SessionDetail withImplementation(ImplementationView view) {
            return new SessionDetail(id, projectId, name, state, updatedAt, latestVersion, jiraKey, linkedTicket, origin,
                    need, language, progress, currentBatch, answeredQuestions, warnings, revision, view,
                    lostJiraIssueKey, written, ticketText, ticketChanged, nature);
        }
    }

    /** {@code conversationId} : discussion d'une version {@code DISCUSSION}, tant qu'elle existe (011). */
    record VersionSummary(int number, String origin, Instant createdAt, boolean pushedToJira, UUID conversationId) {
    }

    /**
     * {@code contextUpdatedAt} : date de la fiche générale utilisée, absente sans fiche (FR-013d) ;
     * {@code architecture} : faits calculés par l'outil (FR-039 à FR-041) ; {@code links} : adresse
     * des sources de la connaissance (ticket Jira, page web), par référence ; {@code conversationId} :
     * discussion d'où vient la version ou la proposition (011).
     */
    record SpecificationView(int number, String origin, Instant createdAt, String title, String summary,
            String details, List<UseCase> useCases, List<AcceptanceScenario> scenarios, List<Assumption> assumptions,
            List<Requirement> requirements, String markdown, Instant contextUpdatedAt,
            List<SpecificationContent.AdrDeviation> adrDeviations, ArchitectureView architecture,
            Map<String, String> links, UUID conversationId, UserStory story, List<String> splitProposal,
            List<SourceDeviation> sourceDeviations, List<OpenQuestion> openQuestions,
            List<KnowledgeSelection.ExploredDocument> explorations) {

        SpecificationView withLinks(Map<String, String> newLinks) {
            return new SpecificationView(number, origin, createdAt, title, summary, details, useCases, scenarios,
                    assumptions, requirements, markdown, contextUpdatedAt, adrDeviations, architecture, newLinks,
                    conversationId, story, splitProposal, sourceDeviations, openQuestions, explorations);
        }
    }

    /** Modules impactés, échanges et constats de production de la sélection enregistrée (R22, R24). */
    record ArchitectureView(List<KnowledgeSelection.ImpactedModule> modules, List<ArchitectureModel.Exchange> exchanges,
            List<ArchitectureModel.DeploymentFact> deploymentFacts) {

        static ArchitectureView of(KnowledgeSelection k) {
            return new ArchitectureView(k.modules(), k.exchanges(), k.deploymentFacts());
        }
    }

    record ProposalView(UUID proposalId, int baseVersion, SpecificationView proposed, String unifiedDiff) {

        ProposalView withLinks(Map<String, String> links) {
            return new ProposalView(proposalId, baseVersion, proposed.withLinks(links), unifiedDiff);
        }
    }

    private SessionViews() {
    }

    static SessionSummary summary(Session s, int latestVersion, LinkedJiraTicket ticket, ImplementationStatus status) {
        StoryProgress p = StoryProgress.of(s.state(), latestVersion, ticket == null ? null : ticket.syncState(), false,
                false, status, true);
        return new SessionSummary(s.id(), s.name(), s.state().name(), s.updatedAt(),
                latestVersion == 0 ? null : latestVersion, ticket == null ? null : ticket.issueKey(), true, status.name(),
                null, latestVersion > 0, p.stage().name(), p.nextAction().name(), s.updatedAt(), s.nature().name(),
                null, false);
    }

    /**
     * @param ticketChanged ticket modifié dans Jira depuis l'import d'une story sans version (026)
     * @param linkLost      ticket lié supprimé dans Jira (024)
     */
    static SessionSummary summary(ManageSessions.Entry e, LinkedJiraTicket ticket, PendingPoints pending,
            boolean ticketChanged, boolean linkLost) {
        SessionListing s = e.session();
        StoryProgress p = StoryProgress.of(s.state(), e.latestVersion(), ticket == null ? null : ticket.syncState(),
                ticketChanged, linkLost, s.implementationStatus(), s.readable());
        return new SessionSummary(s.id(), s.name(), s.state() == null ? null : s.state().name(), s.updatedAt(),
                e.latestVersion() == 0 ? null : e.latestVersion(), ticket == null ? null : ticket.issueKey(), s.readable(),
                s.implementationStatus().name(), pending, e.latestVersion() > 0, p.stage().name(), p.nextAction().name(),
                e.lastActivityAt(), s.nature().name(), null,
                // 037 (R6) : une version avec des points à traiter, ou le texte du ticket d'une story pas encore rédigée
                s.readable() && (pending != null || e.latestVersion() == 0 && ticket != null));
    }

    static LinkedTicketView ticket(LinkedJiraTicket t) {
        return ticket(t, null);
    }

    static LinkedTicketView ticket(LinkedJiraTicket t, SessionRelation relation) {
        return ticket(t, relation, null);
    }

    static LinkedTicketView ticket(LinkedJiraTicket t, SessionRelation relation, String labelWarning) {
        return t == null ? null : new LinkedTicketView(t.issueKey(), t.issueUrl(), t.syncState().name(), t.linkedVersionNumber(),
                relation == null ? null : relation.relatesTo(), relation == null ? null : relation.link().name(),
                labelWarning);
    }

    static SessionDetail detail(SessionSnapshot snapshot, int latestVersion, LinkedJiraTicket ticket) {
        return detail(snapshot, latestVersion, ticket, Implementation.initial());
    }

    static SessionDetail detail(SessionSnapshot snapshot, int latestVersion, LinkedJiraTicket ticket,
            Implementation implementation) {
        return detail(snapshot, latestVersion, ticket, implementation, null);
    }

    /** {@code lostJiraIssueKey} : ticket lié supprimé dans Jira (024), montré tant qu'aucun autre n'est lié. */
    static SessionDetail detail(SessionSnapshot snapshot, int latestVersion, LinkedJiraTicket ticket,
            Implementation implementation, String lostJiraIssueKey) {
        return detail(snapshot, latestVersion, ticket, implementation, lostJiraIssueKey, false);
    }

    /**
     * 026 : {@code ticketChanged} : le ticket d'une story encore sans version a changé dans Jira
     * depuis l'import (R7) ; 035 : ou un ticket surveillé a changé depuis le dernier échange.
     */
    static SessionDetail detail(SessionSnapshot snapshot, int latestVersion, LinkedJiraTicket ticket,
            Implementation implementation, String lostJiraIssueKey, boolean ticketChanged) {
        implementation = implementation == null ? Implementation.initial() : implementation;
        Session s = snapshot.session();
        Questionnaire q = snapshot.questionnaire();
        List<String> warnings = new ArrayList<>(snapshot.warnings());
        ConcludeQuestionnaire.warnings(s, q).stream().filter(w -> !warnings.contains(w)).forEach(warnings::add);
        Questionnaire.Progress p = q.progress();
        return new SessionDetail(s.id(), s.projectId(), s.name(), s.state().name(), s.updatedAt(), latestVersion == 0 ? null : latestVersion,
                ticket == null ? null : ticket.issueKey(), ticket(ticket), s.origin().name(), s.need().text(), s.language().code(), new Progress(p.answered(), p.skipped(), p.total()),
                q.currentBatch().stream().map(SessionViews::question).toList(),
                q.treated().stream().map(SessionViews::question).toList(), warnings,
                new RevisionView(snapshot.revision().removed(), snapshot.revision().added()),
                ImplementationView.of(implementation), ticket == null ? lostJiraIssueKey : null, latestVersion > 0,
                ticket == null ? null : ticket.importedText(), ticketChanged, s.nature().name());
    }

    static QuestionView question(Question q) {
        return new QuestionView(q.id(), q.theme().name(), q.label(), q.rationale(), q.suggestions(), q.defaultValue(),
                q.state(), q.answer() == null ? null : q.answer().value());
    }

    /** {@code pushedToJira} : c'est la dernière version envoyée vers le ticket lié. */
    static VersionSummary versionSummary(SpecificationVersion v, LinkedJiraTicket ticket, UUID conversationId) {
        boolean pushed = ticket != null && ticket.lastPushedAt() != null && ticket.linkedVersionNumber() == v.number();
        return new VersionSummary(v.number(), v.origin().name(), v.createdAt(), pushed, conversationId);
    }

    static SpecificationView specification(SpecificationVersion v) {
        return specification(v, null);
    }

    static SpecificationView specification(SpecificationVersion v, UUID conversationId) {
        var c = v.content();
        return new SpecificationView(v.number(), v.origin().name(), v.createdAt(), c.title(), c.summary(), c.details(),
                c.useCases(), c.scenarios(), c.assumptions(), c.requirements(), v.markdown(), v.contextUpdatedAt(),
                c.adrDeviations(), ArchitectureView.of(v.knowledge()), Map.of(), conversationId, c.story(),
                c.splitProposal(), c.sourceDeviations(), c.openQuestions(), v.knowledge().explorations());
    }

    /** La proposition est présentée comme la version qu'elle deviendra si elle est acceptée. */
    static ProposalView proposal(ProposalStore.Proposal p) {
        var c = p.content();
        return new ProposalView(p.id(), p.baseVersion(), new SpecificationView(p.baseVersion() + 1, p.origin().name(),
                p.createdAt(), c.title(), c.summary(), c.details(), c.useCases(), c.scenarios(), c.assumptions(), c.requirements(),
                p.markdown(), p.contextUpdatedAt(), c.adrDeviations(), ArchitectureView.of(p.knowledge().selection()),
                Map.of(), p.conversationId(), c.story(), c.splitProposal(), c.sourceDeviations(), c.openQuestions(),
                p.knowledge().selection().explorations()),
                p.unifiedDiff());
    }
}
