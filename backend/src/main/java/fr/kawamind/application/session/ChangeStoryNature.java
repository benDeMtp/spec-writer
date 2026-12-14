package fr.kawamind.application.session;

import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.port.ClockPort;
import fr.kawamind.domain.port.SessionRepository;
import fr.kawamind.domain.session.Session;
import fr.kawamind.domain.session.StoryNature;
import java.util.UUID;

/**
 * Dit ou change la nature d'une story (030, R11). Les versions existantes ne changent pas (FR-010) ;
 * une rédaction en cours garde la nature lue à son lancement.
 */
public class ChangeStoryNature {

    private final SessionRepository sessions;
    private final ClockPort clock;

    public ChangeStoryNature(SessionRepository sessions, ClockPort clock) {
        this.sessions = sessions;
        this.clock = clock;
    }

    public Session run(UUID sessionId, StoryNature nature) {
        if (nature == null) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "La nature est FUNCTIONAL ou TECHNICAL.");
        }
        Session session = sessions.find(sessionId).orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND));
        Session changed = session.withNature(nature, clock.now());
        sessions.save(changed,
                sessions.questionnaire(sessionId).orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND)));
        return changed;
    }
}
