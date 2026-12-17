package fr.kawamind.application.session;

import fr.kawamind.application.knowledge.SessionKnowledge;
import fr.kawamind.domain.consent.ConsentPolicy;
import fr.kawamind.domain.consent.ConsentService;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.port.ClockPort;
import fr.kawamind.domain.port.IdGenerator;
import fr.kawamind.domain.port.LlmClient;
import fr.kawamind.domain.port.SessionRepository;
import fr.kawamind.domain.port.SpecificationRepository;
import fr.kawamind.domain.question.Questionnaire;
import fr.kawamind.domain.session.Session;
import fr.kawamind.domain.session.SpecificationLock;
import java.util.List;
import java.util.UUID;

/**
 * Lance la rédaction d'une story reprise telle quelle (026, US3, R5) : premier lot de questions
 * déduit du texte du ticket. Sans question à poser, la story reste prête à générer. Pas d'étape
 * « tickets proches » : la story est déjà le ticket. Une story implémentée ne se rédige pas (032).
 */
public class StartQuestioning {

    private final SessionRepository sessions;
    private final SpecificationRepository versions;
    private final LlmClient llm;
    private final ConsentPolicy consent;
    private final ClockPort clock;
    private final IdGenerator ids;
    private final SessionKnowledge knowledge;

    public StartQuestioning(SessionRepository sessions, SpecificationRepository versions, LlmClient llm,
            ConsentPolicy consent, ClockPort clock, IdGenerator ids, SessionKnowledge knowledge) {
        this.sessions = sessions;
        this.versions = versions;
        this.llm = llm;
        this.consent = consent;
        this.clock = clock;
        this.ids = ids;
        this.knowledge = knowledge;
    }

    public SessionSnapshot run(UUID sessionId) {
        Session session = sessions.find(sessionId).orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND));
        SpecificationLock.requireEditable(sessions, sessionId);
        Questionnaire questionnaire = sessions.questionnaire(sessionId).orElse(Questionnaire.empty());
        if (!questionnaire.questions().isEmpty() || versions.lastNumber(sessionId) > 0) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED,
                    "Cette story est déjà en cours de rédaction : reprenez son questionnaire ou sa spécification.");
        }
        consent.requireGranted(ConsentService.COPILOT);
        Questionnaire asked = NextBatch.ask(llm, ids, session, questionnaire, knowledge);
        Session updated = asked.pending().isEmpty() ? session.readyToGenerate(clock.now())
                : session.questioning(clock.now());
        sessions.save(updated, asked);
        return new SessionSnapshot(updated, asked, List.of());
    }
}
