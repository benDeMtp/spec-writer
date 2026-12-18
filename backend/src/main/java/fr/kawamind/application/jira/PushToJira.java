package fr.kawamind.application.jira;

import fr.kawamind.application.knowledge.SessionKnowledge;
import fr.kawamind.application.specification.OperationRegistry;
import fr.kawamind.application.specification.ProposalStore;
import fr.kawamind.domain.consent.ConsentPolicy;
import fr.kawamind.domain.consent.ConsentService;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.jira.ConflictDetector;
import fr.kawamind.domain.jira.ConflictResolution;
import fr.kawamind.domain.jira.IssueTrackerException;
import fr.kawamind.domain.jira.JiraIssue;
import fr.kawamind.domain.jira.LinkedJiraTicket;
import fr.kawamind.domain.knowledge.ProjectKnowledge;
import fr.kawamind.domain.port.ClockPort;
import fr.kawamind.domain.port.IdGenerator;
import fr.kawamind.domain.port.IssueTracker;
import fr.kawamind.domain.port.LinkedTicketRepository;
import fr.kawamind.domain.port.LlmClient;
import fr.kawamind.domain.port.PerimeterRepository;
import fr.kawamind.domain.port.ProjectRepository;
import fr.kawamind.domain.port.SessionRepository;
import fr.kawamind.domain.port.SpecificationRepository;
import fr.kawamind.domain.port.WikiMarkup;
import fr.kawamind.domain.question.Questionnaire;
import fr.kawamind.domain.session.Session;
import fr.kawamind.domain.session.SpecificationLock;
import fr.kawamind.domain.sources.PerimeterSnapshot;
import fr.kawamind.domain.specification.MarkdownRenderer;
import fr.kawamind.domain.specification.SpecificationContent;
import fr.kawamind.domain.specification.SpecificationVersion;
import fr.kawamind.domain.specification.VersionOrigin;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Envoie la description d'une version vers le ticket lié, après confirmation (FR-047). Jira est
 * relu juste avant l'écriture : s'il a changé depuis la dernière lecture, rien n'est écrit sans
 * un choix explicite (FR-048) : écraser, reprendre la version Jira, ou intégrer soi-même les
 * changements montrés par le diff (035).
 */
public class PushToJira {

    /** Issue de l'envoi. */
    public sealed interface Outcome {
    }

    /** Envoi fait ({@code OVERWRITE} ou pas de conflit). */
    public record Pushed(LinkedJiraTicket ticket) implements Outcome {
    }

    /**
     * Ticket modifié dans Jira : rien n'a été écrit, l'utilisateur doit choisir. 035 : {@code jiraDiff}
     * va du texte de référence au texte Jira actuel ; nul si la référence n'est pas connue.
     */
    public record Conflict(String jiraDescriptionMarkdown, String localMarkdown, Instant jiraUpdated, String jiraDiff,
            boolean referenceKnown) implements Outcome {
    }

    /** {@code TAKE_JIRA} : la version Jira est devenue une version locale. */
    public record TakenFromJira(SpecificationVersion version, LinkedJiraTicket ticket) implements Outcome {
    }

    /** {@code INTEGRATE} : la référence avance, les modifications locales restent à envoyer (035). */
    public record Integrated(LinkedJiraTicket ticket) implements Outcome {
    }

    private fr.kawamind.domain.port.TextDiff diff;
    private final IssueTracker tracker;
    private final JiraAccess jira;
    private final WikiMarkup markup;
    private final LlmClient llm;
    private final ConsentPolicy consent;
    private final SessionRepository sessions;
    private final SpecificationRepository versions;
    private final LinkedTicketRepository tickets;
    private final ClockPort clock;
    private final IdGenerator ids;
    private final SessionKnowledge knowledge;
    private final OperationRegistry operations;
    /** Périmètre repris de la discussion (013, US5) : la version reprise de Jira le garde. */
    private final PerimeterRepository perimeters;
    /** 035 : référence du ticket posée à chaque échange ; nul : non tenue. */
    private TicketReferences references;

    public PushToJira(IssueTracker tracker, JiraAccess jira, WikiMarkup markup, LlmClient llm, ConsentPolicy consent,
            SessionRepository sessions, ProjectRepository projects, SpecificationRepository versions,
            LinkedTicketRepository tickets, ProposalStore proposals, ClockPort clock, IdGenerator ids) {
        this(tracker, jira, markup, llm, consent, sessions, versions, tickets, proposals, clock, ids,
                SessionKnowledge.sheetOnly(projects));
    }

    public PushToJira(IssueTracker tracker, JiraAccess jira, WikiMarkup markup, LlmClient llm, ConsentPolicy consent,
            SessionRepository sessions, SpecificationRepository versions, LinkedTicketRepository tickets,
            ProposalStore proposals, ClockPort clock, IdGenerator ids, SessionKnowledge knowledge) {
        this(tracker, jira, markup, llm, consent, sessions, versions, tickets, proposals, clock, ids, knowledge,
                new OperationRegistry());
    }

    /**
     * {@code operations} : la reprise appelle l'IA ; l'envoi bloque les suppressions (FR-019 de 002).
     * {@code proposals} n'est plus utilisé depuis le retrait de la fusion par l'IA (035).
     */
    public PushToJira(IssueTracker tracker, JiraAccess jira, WikiMarkup markup, LlmClient llm, ConsentPolicy consent,
            SessionRepository sessions, SpecificationRepository versions, LinkedTicketRepository tickets,
            ProposalStore proposals, ClockPort clock, IdGenerator ids, SessionKnowledge knowledge,
            OperationRegistry operations) {
        this(tracker, jira, markup, llm, consent, sessions, versions, tickets, proposals, clock, ids, knowledge, operations,
                null);
    }

    public PushToJira(IssueTracker tracker, JiraAccess jira, WikiMarkup markup, LlmClient llm, ConsentPolicy consent,
            SessionRepository sessions, SpecificationRepository versions, LinkedTicketRepository tickets,
            ProposalStore proposals, ClockPort clock, IdGenerator ids, SessionKnowledge knowledge,
            OperationRegistry operations, PerimeterRepository perimeters) {
        this.perimeters = perimeters;
        this.operations = operations;
        this.knowledge = knowledge;
        this.tracker = tracker;
        this.jira = jira;
        this.markup = markup;
        this.llm = llm;
        this.consent = consent;
        this.sessions = sessions;
        this.versions = versions;
        this.tickets = tickets;
        this.clock = clock;
        this.ids = ids;
    }

    public Outcome run(UUID sessionId, int versionNumber, boolean confirm, ConflictResolution resolution) {
        OperationRegistry.Operation operation = operations.begin(sessionId);
        try {
            return push(sessionId, versionNumber, confirm, resolution);
        } finally {
            operation.close();
        }
    }

    /**
     * 035 (US2) : « Reprendre la version Jira » depuis l'alerte d'un ticket modifié, sans passer par
     * l'envoi ; la référence avance, ce qui retire l'alerte.
     */
    public TakenFromJira takeJira(UUID sessionId) {
        OperationRegistry.Operation operation = operations.begin(sessionId);
        try {
            JiraAccess.Target target = jira.require();
            Session session = sessions.find(sessionId).orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND));
            SpecificationLock.requireEditable(sessions, sessionId);
            LinkedJiraTicket ticket = tickets.findBySession(sessionId).orElseThrow(
                    () -> new DomainException(ErrorCode.NOT_FOUND, "Cette session n'est liée à aucun ticket."));
            return takeJira(session, ticket, GetJiraIssue.read(tracker, target, ticket.issueKey()));
        } finally {
            operation.close();
        }
    }

    private Outcome push(UUID sessionId, int versionNumber, boolean confirm, ConflictResolution resolution) {
        if (!confirm) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "L'envoi vers Jira doit être confirmé.");
        }
        JiraAccess.Target target = jira.require();
        Session session = sessions.find(sessionId).orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND));
        SpecificationLock.requireEditable(sessions, sessionId);
        LinkedJiraTicket ticket = tickets.findBySession(sessionId)
                .orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND, "Cette session n'est liée à aucun ticket."));
        SpecificationVersion version = versions.find(sessionId, versionNumber)
                .orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND));

        JiraIssue current = GetJiraIssue.read(tracker, target, ticket.issueKey());
        boolean changed = ConflictDetector.changedSince(ticket, current.updated(), current.description());
        if (!changed) {
            return push(target, ticket, version);
        }
        if (resolution == null) {
            tickets.save(ticket.conflict());
            String reference = references == null ? null
                    : references.reference(sessionId, ticket.issueKey()).orElse(null);
            String jiraDiff = reference == null || diff == null ? null
                    : diff.unified(reference, references.text(current, ticket.issueUrl()), "Référence", "Jira");
            return new Conflict(markup.toMarkdown(current.description(), ticket.issueUrl()), version.markdown(),
                    current.updated(), jiraDiff, reference != null);
        }
        return switch (resolution) {
            case OVERWRITE -> push(target, ticket, version);
            case TAKE_JIRA -> takeJira(session, ticket, current);
            case INTEGRATE -> integrate(ticket, current);
        };
    }

    private Pushed push(JiraAccess.Target target, LinkedJiraTicket ticket, SpecificationVersion version) {
        try {
            tracker.updateDescription(target.endpoint(), ticket.issueKey(), markup.toWiki(version.markdown()));
        } catch (IssueTrackerException e) {
            throw e.toDomain();
        }
        // Jira date et peut normaliser la description : la référence est ce qu'il renvoie après l'écriture
        JiraIssue written = GetJiraIssue.read(tracker, target, ticket.issueKey());
        LinkedJiraTicket pushed = ticket.pushed(version.number(), written.updated(),
                ConflictDetector.hash(written.description()), clock.now());
        tickets.save(pushed);
        exchanged(ticket.sessionId(), written, ticket.issueUrl());
        return new Pushed(pushed);
    }

    private TakenFromJira takeJira(Session session, LinkedJiraTicket ticket, JiraIssue current) {
        consent.requireGranted(ConsentService.COPILOT);
        ProjectKnowledge used = knowledge.forSpecification(session, List.of());
        SpecificationContent content = ImportJiraIssue.structure(llm, markup.toMarkdown(current.description(), ticket.issueUrl()),
                session.language(), used, session.nature());
        PerimeterSnapshot perimeter = perimeters == null ? null : perimeters.snapshot(session.id()).orElse(null);
        if (perimeter != null) {
            content = perimeter.withAssumptions(content, session.language());
        }
        int number = versions.nextNumber(session.id());
        SpecificationVersion taken = new SpecificationVersion(ids.next(), session.id(), number, content,
                "jira-import:" + current.key() + ":" + current.updated(), VersionOrigin.JIRA_IMPORT,
                MarkdownRenderer.render(content, session.language(), used.selection(), perimeter), clock.now())
                .withKnowledge(used);
        // la feature a pu passer à « implémentée » pendant l'appel au LLM (research.md R7)
        SpecificationLock.requireEditable(sessions, session.id());
        versions.save(taken);
        sessions.save(session.generated(clock.now()), sessions.questionnaire(session.id()).orElseGet(Questionnaire::empty));
        LinkedJiraTicket reimported = ticket.reimported(number, current.updated(), ConflictDetector.hash(current.description()));
        tickets.save(reimported);
        exchanged(session.id(), current, ticket.issueUrl());
        return new TakenFromJira(taken, reimported);
    }

    /** 035 (US4) : « Je les intègre moi-même » : rien n'est écrit dans Jira, la référence avance. */
    private Integrated integrate(LinkedJiraTicket ticket, JiraIssue current) {
        LinkedJiraTicket merged = ticket.merged(current.updated(), ConflictDetector.hash(current.description()));
        tickets.save(merged);
        exchanged(ticket.sessionId(), current, ticket.issueUrl());
        return new Integrated(merged);
    }

    /** 035 (R3) : l'échange pose le texte de référence du ticket. */
    public PushToJira withReferences(TicketReferences ticketReferences) {
        this.references = ticketReferences;
        return this;
    }

    /** 035 (US4) : le conflit montre le diff Jira depuis la référence. */
    public PushToJira withDiff(fr.kawamind.domain.port.TextDiff textDiff) {
        this.diff = textDiff;
        return this;
    }

    private void exchanged(java.util.UUID sessionId, fr.kawamind.domain.jira.JiraIssue issue, String issueUrl) {
        if (references != null && issue != null) {
            references.exchanged(sessionId, issue, issueUrl);
        }
    }
}
