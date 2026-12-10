package fr.kawamind.application.specification;

import fr.kawamind.application.knowledge.SessionKnowledge;
import fr.kawamind.domain.consent.ConsentPolicy;
import fr.kawamind.domain.consent.ConsentService;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.knowledge.ProjectKnowledge;
import fr.kawamind.domain.llm.GenerationRequest;
import fr.kawamind.domain.llm.QuestionAndAnswer;
import fr.kawamind.domain.port.ClockPort;
import fr.kawamind.domain.port.IdGenerator;
import fr.kawamind.domain.port.LlmClient;
import fr.kawamind.domain.port.LinkedTicketRepository;
import fr.kawamind.domain.port.PerimeterRepository;
import fr.kawamind.domain.port.ProjectRepository;
import fr.kawamind.domain.port.SessionRepository;
import fr.kawamind.domain.port.SpecificationRepository;
import fr.kawamind.domain.question.Question;
import fr.kawamind.domain.question.Questionnaire;
import fr.kawamind.domain.session.Session;
import fr.kawamind.domain.session.SpecificationLock;
import fr.kawamind.domain.sources.PerimeterSnapshot;
import fr.kawamind.domain.specification.InputFingerprint;
import fr.kawamind.domain.specification.MarkdownRenderer;
import fr.kawamind.domain.specification.SpecificationContent;
import fr.kawamind.domain.specification.SpecificationVersion;
import fr.kawamind.domain.specification.VersionOrigin;
import java.util.List;
import java.util.UUID;

/**
 * Génère une version de la spécification (FR-010 à FR-015, FR-018). À entrées identiques, la
 * version existante est renvoyée sans appel au LLM. Une sortie qui échoue au contrôle de structure
 * ou de traçabilité est redemandée 2 fois avec ses écarts, puis refusée : aucune version invalide
 * n'est enregistrée.
 */
public class GenerateSpecification {

    public record Generated(SpecificationVersion version, boolean reused) {
    }

    private final OperationRegistry operations;
    private final SessionRepository sessions;
    private final SpecificationRepository versions;
    private final LlmClient llm;
    private final ConsentPolicy consent;
    private final ClockPort clock;
    private final IdGenerator ids;
    private final String toolVersion;
    private final SessionKnowledge knowledge;
    /** Périmètre repris de la discussion (013, US5) ; nul hors de l'application. */
    private final PerimeterRepository perimeters;
    /** Tickets liés (026, R8) ; nul hors de l'application : le lien n'est pas suivi. */
    private final LinkedTicketRepository tickets;

    public GenerateSpecification(SessionRepository sessions, ProjectRepository projects, SpecificationRepository versions,
            LlmClient llm, ConsentPolicy consent, ClockPort clock, IdGenerator ids, String toolVersion) {
        this(sessions, versions, llm, consent, clock, ids, toolVersion, SessionKnowledge.sheetOnly(projects));
    }

    public GenerateSpecification(SessionRepository sessions, SpecificationRepository versions, LlmClient llm,
            ConsentPolicy consent, ClockPort clock, IdGenerator ids, String toolVersion, SessionKnowledge knowledge) {
        this(sessions, versions, llm, consent, clock, ids, toolVersion, knowledge, new OperationRegistry());
    }

    /** {@code operations} : la rédaction est une opération de l'IA, qui bloque les suppressions (FR-019 de 002). */
    public GenerateSpecification(SessionRepository sessions, SpecificationRepository versions, LlmClient llm,
            ConsentPolicy consent, ClockPort clock, IdGenerator ids, String toolVersion, SessionKnowledge knowledge,
            OperationRegistry operations) {
        this(sessions, versions, llm, consent, clock, ids, toolVersion, knowledge, operations, null);
    }

    public GenerateSpecification(SessionRepository sessions, SpecificationRepository versions, LlmClient llm,
            ConsentPolicy consent, ClockPort clock, IdGenerator ids, String toolVersion, SessionKnowledge knowledge,
            OperationRegistry operations, PerimeterRepository perimeters) {
        this(sessions, versions, llm, consent, clock, ids, toolVersion, knowledge, operations, perimeters, null);
    }

    public GenerateSpecification(SessionRepository sessions, SpecificationRepository versions, LlmClient llm,
            ConsentPolicy consent, ClockPort clock, IdGenerator ids, String toolVersion, SessionKnowledge knowledge,
            OperationRegistry operations, PerimeterRepository perimeters, LinkedTicketRepository tickets) {
        this.tickets = tickets;
        this.perimeters = perimeters;
        this.operations = operations;
        this.sessions = sessions;
        this.knowledge = knowledge;
        this.versions = versions;
        this.llm = llm;
        this.consent = consent;
        this.clock = clock;
        this.ids = ids;
        this.toolVersion = toolVersion;
    }

    public Generated run(UUID sessionId) {
        OperationRegistry.Operation operation = operations.begin(sessionId);
        try {
            return generate(sessionId);
        } finally {
            operation.close();
        }
    }

    private Generated generate(UUID sessionId) {
        Session session = sessions.find(sessionId).orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND));
        SpecificationLock.requireEditable(sessions, sessionId);
        Questionnaire questionnaire = sessions.questionnaire(sessionId).orElseThrow();
        if (questionnaire.hasPendingContradiction()) {
            throw new DomainException(ErrorCode.CONTRADICTION_UNRESOLVED);
        }
        List<Question> treated = questionnaire.treated();
        List<QuestionAndAnswer> answers = DraftValidation.answers(treated);
        ProjectKnowledge used = knowledge.forSpecification(session, answers);
        String fingerprint = InputFingerprint.of(session.need().text(), treated, toolVersion, session.language(),
                used.fingerprint(), session.nature());
        var existing = versions.findByFingerprint(sessionId, fingerprint);
        if (existing.isPresent()) {
            return new Generated(existing.get(), true);
        }
        consent.requireGranted(ConsentService.COPILOT);

        GenerationRequest request = new GenerationRequest(session.need().text(), session.language(), answers, null, used,
                session.nature());
        SpecificationContent content = DraftValidation.produce(
                correction -> llm.generateSpecification(correction == null ? request : request.withCorrection(correction)),
                treated, session.language(), ErrorCode.LLM_INVALID_OUTPUT, used, DraftValidation.Discussion.NONE,
                session.nature());
        // 013 : les modules à vérifier deviennent des hypothèses, numérotées après celles du LLM
        PerimeterSnapshot perimeter = perimeters == null ? null : perimeters.snapshot(sessionId).orElse(null);
        if (perimeter != null) {
            content = perimeter.withAssumptions(content, session.language());
        }
        SpecificationVersion version = new SpecificationVersion(ids.next(), sessionId, versions.nextNumber(sessionId),
                content, fingerprint, VersionOrigin.GENERATED,
                MarkdownRenderer.render(content, session.language(), used.selection(), perimeter), clock.now())
                .withKnowledge(used);
        // la feature a pu passer à « implémentée » pendant l'appel au LLM (research.md R7)
        SpecificationLock.requireEditable(sessions, sessionId);
        versions.save(version);
        // 026 (R8) : la version rédigée est en avance sur le ticket lié
        if (tickets != null) {
            tickets.findBySession(sessionId).ifPresent(t -> tickets.save(t.localAhead()));
        }
        Session named = version.number() == 1 ? session.withProposedName(content.title(), clock.now()) : session;
        sessions.save(named.generated(clock.now()), questionnaire);
        return new Generated(version, false);
    }
}
