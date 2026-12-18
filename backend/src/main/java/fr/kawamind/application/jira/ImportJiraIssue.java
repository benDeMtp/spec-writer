package fr.kawamind.application.jira;

import fr.kawamind.domain.port.TechnicalIssueTypesRepository;
import fr.kawamind.domain.session.StoryNature;
import fr.kawamind.application.knowledge.SessionKnowledge;
import fr.kawamind.domain.knowledge.ProjectKnowledge;
import fr.kawamind.domain.project.Project;
import fr.kawamind.application.project.CurrentProject;
import fr.kawamind.application.specification.DraftValidation;
import fr.kawamind.domain.consent.ConsentPolicy;
import fr.kawamind.domain.consent.ConsentService;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.jira.ConflictDetector;
import fr.kawamind.domain.jira.JiraIssue;
import fr.kawamind.domain.jira.LinkedJiraTicket;
import fr.kawamind.domain.llm.StructureImportRequest;
import fr.kawamind.domain.port.ClockPort;
import fr.kawamind.domain.port.IdGenerator;
import fr.kawamind.domain.port.IssueTracker;
import fr.kawamind.domain.port.LinkedTicketRepository;
import fr.kawamind.domain.port.LlmClient;
import fr.kawamind.domain.port.ProjectRepository;
import fr.kawamind.domain.port.SessionRepository;
import fr.kawamind.domain.port.SpecificationRepository;
import fr.kawamind.domain.port.WikiMarkup;
import fr.kawamind.domain.question.Questionnaire;
import fr.kawamind.domain.session.Language;
import fr.kawamind.domain.session.Need;
import fr.kawamind.domain.session.Session;
import fr.kawamind.domain.specification.MarkdownRenderer;
import fr.kawamind.domain.specification.SpecificationContent;
import fr.kawamind.domain.specification.SpecificationVersion;
import fr.kawamind.domain.specification.VersionOrigin;
import java.util.List;
import java.util.UUID;
import java.util.Optional;

/**
 * Importe un ticket Jira en session liée (FR-046, US6-5) : le besoin est la description convertie en
 * Markdown, la première version est structurée par le LLM. La session est créée dans le projet
 * courant (FR-004 de 002). Jira n'est jamais modifié. En cas d'échec, rien n'est enregistré.
 */
public class ImportJiraIssue {

    private java.util.function.Consumer<java.util.UUID> onLinked;
    /** 035 : référence du ticket posée à chaque échange ; nul : non tenue. */
    private TicketReferences references;

    /**
     * {@code existing} : le ticket était déjà lié ; c'est sa spécification, rien n'est importé (011, US4).
     * {@code version} est nul pour une story reprise telle quelle et pas encore rédigée (026).
     */
    public record Imported(Session session, SpecificationVersion version, LinkedJiraTicket ticket, boolean truncated,
            boolean existing, String labelWarning) {

        public Imported(Session session, SpecificationVersion version, LinkedJiraTicket ticket, boolean truncated) {
            this(session, version, ticket, truncated, false, null);
        }

        public Imported(Session session, SpecificationVersion version, LinkedJiraTicket ticket, boolean truncated,
                boolean existing) {
            this(session, version, ticket, truncated, existing, null);
        }
    }

    private final IssueTracker tracker;
    private final JiraAccess jira;
    private final WikiMarkup markup;
    private final LlmClient llm;
    private final ConsentPolicy consent;
    private final SessionRepository sessions;
    private final ProjectRepository projects;
    private final SpecificationRepository versions;
    private final LinkedTicketRepository tickets;
    private final ClockPort clock;
    private final IdGenerator ids;
    private final SessionKnowledge knowledge;
    /** Label de reconnaissance (024) ; sans lui (null), le ticket repris n'est pas étiqueté. */
    private final JiraLabelling labelling;
    /** 030 (R10) : types de ticket importés comme stories techniques ; sans réglage (null), fonctionnelles. */
    private final TechnicalIssueTypesRepository technicalTypes;

    public ImportJiraIssue(IssueTracker tracker, JiraAccess jira, WikiMarkup markup, LlmClient llm, ConsentPolicy consent,
            SessionRepository sessions, ProjectRepository projects, SpecificationRepository versions,
            LinkedTicketRepository tickets, ClockPort clock, IdGenerator ids) {
        this(tracker, jira, markup, llm, consent, sessions, projects, versions, tickets, clock, ids,
                SessionKnowledge.sheetOnly(projects));
    }

    public ImportJiraIssue(IssueTracker tracker, JiraAccess jira, WikiMarkup markup, LlmClient llm, ConsentPolicy consent,
            SessionRepository sessions, ProjectRepository projects, SpecificationRepository versions,
            LinkedTicketRepository tickets, ClockPort clock, IdGenerator ids, SessionKnowledge knowledge) {
        this(tracker, jira, markup, llm, consent, sessions, projects, versions, tickets, clock, ids, knowledge, null);
    }

    public ImportJiraIssue(IssueTracker tracker, JiraAccess jira, WikiMarkup markup, LlmClient llm, ConsentPolicy consent,
            SessionRepository sessions, ProjectRepository projects, SpecificationRepository versions,
            LinkedTicketRepository tickets, ClockPort clock, IdGenerator ids, SessionKnowledge knowledge,
            JiraLabelling labelling) {
        this(tracker, jira, markup, llm, consent, sessions, projects, versions, tickets, clock, ids, knowledge, labelling,
                null);
    }

    public ImportJiraIssue(IssueTracker tracker, JiraAccess jira, WikiMarkup markup, LlmClient llm, ConsentPolicy consent,
            SessionRepository sessions, ProjectRepository projects, SpecificationRepository versions,
            LinkedTicketRepository tickets, ClockPort clock, IdGenerator ids, SessionKnowledge knowledge,
            JiraLabelling labelling, TechnicalIssueTypesRepository technicalTypes) {
        this.technicalTypes = technicalTypes;
        this.labelling = labelling;
        this.knowledge = knowledge;
        this.tracker = tracker;
        this.jira = jira;
        this.markup = markup;
        this.llm = llm;
        this.consent = consent;
        this.sessions = sessions;
        this.projects = projects;
        this.versions = versions;
        this.tickets = tickets;
        this.clock = clock;
        this.ids = ids;
    }

    /**
     * 026 (US1, R4) : reprend le ticket tel quel, en story liée sans version, sans consentement
     * Copilot ni appel au modèle. Le texte entier est gardé sur le lien ; le besoin en reçoit le
     * début. Un ticket déjà lié rend sa story.
     */
    public Imported asIs(String issueKey) {
        return asIs(issueKey, CurrentProject.resolve(projects).id());
    }

    /** 034 (R5) : import tel quel dans un projet donné (celui du ticket servi à un agent). */
    public Imported asIs(String issueKey, UUID projectId) {
        Project project = projects.find(projectId)
                .orElseThrow(() -> new DomainException(ErrorCode.PROJECT_NOT_FOUND));
        JiraAccess.Target target = jira.require();
        Optional<Imported> linked = tickets.findByIssueKey(issueKey).flatMap(this::existing);
        if (linked.isPresent()) {
            return linked.get();
        }
        JiraIssue issue = GetJiraIssue.read(tracker, target, issueKey);
        String text = markup.toMarkdown(issue.description(), target.issueUrl(issue.key())).strip();
        boolean truncated = text.length() > Need.MAX_LENGTH;
        Need need = need(truncated ? text.substring(0, Need.MAX_LENGTH) : text, issue.summary());
        Session session = Session.importedAsIs(ids.next(), project.id(), need, issue.summary(),
                nature(project, issue), clock.now());
        String kept = text.length() > LinkedJiraTicket.MAX_IMPORTED_TEXT
                ? text.substring(0, LinkedJiraTicket.MAX_IMPORTED_TEXT) : text;
        LinkedJiraTicket ticket = LinkedJiraTicket.asIs(session.id(), issue.key(), target.issueUrl(issue.key()),
                issue.issueType(),
                issue.updated(), ConflictDetector.hash(issue.description()), kept, clock.now());
        sessions.save(session, Questionnaire.empty());
        tickets.save(ticket);
        exchanged(session.id(), issue, ticket.issueUrl());
        linked(ticket.sessionId());
        String labelWarning = labelling == null ? null
                : labelling.tag(project.id(), target.endpoint(), issue.key(), null);
        return new Imported(session, null, ticket, truncated, false, labelWarning);
    }

    public Imported run(String issueKey) {
        JiraAccess.Target target = jira.require();
        Optional<Imported> linked = tickets.findByIssueKey(issueKey).flatMap(this::existing);
        if (linked.isPresent()) {
            return linked.get();
        }
        JiraIssue issue = GetJiraIssue.read(tracker, target, issueKey);
        consent.requireGranted(ConsentService.COPILOT);

        String text = markup.toMarkdown(issue.description(), target.issueUrl(issue.key())).strip();
        boolean truncated = text.length() > Need.MAX_LENGTH;
        Need need = need(truncated ? text.substring(0, Need.MAX_LENGTH) : text, issue.summary());
        Project project = CurrentProject.resolve(projects);
        Session session = Session.imported(ids.next(), project.id(), need, issue.summary(), nature(project, issue),
                clock.now());
        ProjectKnowledge used = knowledge.forSpecification(session, List.of());
        SpecificationContent content = structure(llm, need.text(), session.language(), used, session.nature());

        SpecificationVersion version = new SpecificationVersion(ids.next(), session.id(), 1, content,
                "jira-import:" + issue.key() + ":" + issue.updated(), VersionOrigin.JIRA_IMPORT,
                MarkdownRenderer.render(content, session.language(), used.selection()), clock.now()).withKnowledge(used);
        LinkedJiraTicket ticket = new LinkedJiraTicket(session.id(), issue.key(), target.issueUrl(issue.key()),
                issue.issueType(), 1,
                issue.updated(), ConflictDetector.hash(issue.description()), clock.now(), null,
                LinkedJiraTicket.SyncState.IN_SYNC);
        sessions.save(session, Questionnaire.empty());
        versions.save(version);
        tickets.save(ticket);
        exchanged(session.id(), issue, ticket.issueUrl());
        linked(ticket.sessionId());
        // 024 (US1) : la story reprise reçoit le label de reconnaissance
        String labelWarning = labelling == null ? null
                : labelling.tag(project.id(), target.endpoint(), issue.key(), null);
        return new Imported(session, version, ticket, truncated, false, labelWarning);
    }

    /** 030 (R10) : nature proposée d'après le type du ticket et le réglage du projet. */
    private StoryNature nature(Project project, JiraIssue issue) {
        boolean technical = technicalTypes != null
                && technicalTypes.find(project.id()).map(t -> t.proposes(issue.issueType())).orElse(false);
        return technical ? StoryNature.TECHNICAL : StoryNature.FUNCTIONAL;
    }

    /** Ticket déjà lié : sa spécification et sa dernière version, pour en discuter (011, US4). */
    /** Story déjà liée au ticket, avec sa dernière version ; sans version (026), {@code version} est nul. */
    private Optional<Imported> existing(LinkedJiraTicket ticket) {
        return sessions.find(ticket.sessionId()).map(s -> new Imported(s, versions.list(s.id()).stream()
                .max(java.util.Comparator.comparingInt(SpecificationVersion::number)).orElse(null), ticket, false,
                true));
    }

    /** La description ; trop courte pour un besoin, elle est précédée du titre du ticket. */
    static Need need(String description, String summary) {
        try {
            return Need.of(description);
        } catch (DomainException tooShort) {
            try {
                return Need.of((summary == null ? "" : summary.strip() + "\n\n") + description);
            } catch (DomainException stillTooShort) {
                throw new DomainException(ErrorCode.IMPORT_UNSTRUCTURABLE, "La description du ticket est trop courte.");
            }
        }
    }

    /** Structuration d'un texte importé ; un texte non structurable donne {@code IMPORT_UNSTRUCTURABLE}. */
    static SpecificationContent structure(LlmClient llm, String text, Language language,
            ProjectKnowledge knowledge, StoryNature nature) {
        StructureImportRequest request = new StructureImportRequest(text, language, null, knowledge, nature);
        return DraftValidation.produce(c -> llm.structureImportedText(request.withCorrection(c)), List.of(), language,
                ErrorCode.IMPORT_UNSTRUCTURABLE, knowledge, DraftValidation.Discussion.NONE, nature);
    }

    /** 033 (FR-012) : la story liée prend le statut de son ticket ; appelé une fois le lien enregistré. */
    /** 035 (R3) : l'échange pose le texte de référence du ticket. */
    public ImportJiraIssue withReferences(TicketReferences ticketReferences) {
        this.references = ticketReferences;
        return this;
    }

    private void exchanged(java.util.UUID sessionId, fr.kawamind.domain.jira.JiraIssue issue, String issueUrl) {
        if (references != null && issue != null) {
            references.exchanged(sessionId, issue, issueUrl);
        }
    }

    public ImportJiraIssue withLinked(java.util.function.Consumer<java.util.UUID> onLinked) {
        this.onLinked = onLinked;
        return this;
    }

    private void linked(java.util.UUID sessionId) {
        if (onLinked == null) {
            return;
        }
        try {
            onLinked.accept(sessionId);
        } catch (RuntimeException e) {
            // le statut se relira à la prochaine synchronisation ou à l'ouverture de la story
            org.jboss.logging.Logger.getLogger(getClass()).warnf(e, "Statut du ticket non relu pour %s", sessionId);
        }
    }
}
