package fr.kawamind.domain.session;

import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Un travail de spécification (data-model.md, Session). Immuable : chaque changement crée une copie.
 * Il appartient à exactement un projet (feature 002, FR-003).
 */
public record Session(
        UUID id,
        UUID projectId,
        String name,
        Need need,
        Language language,
        SessionOrigin origin,
        SessionState state,
        StoryNature nature,
        Instant createdAt,
        Instant updatedAt) {

    public static final int MAX_NAME = 120;

    public Session {
        Objects.requireNonNull(projectId);
        Objects.requireNonNull(nature);
        name = validName(name);
    }

    /** Story fonctionnelle (défaut, 030 FR-001). */
    public Session(UUID id, UUID projectId, String name, Need need, Language language, SessionOrigin origin,
            SessionState state, Instant createdAt, Instant updatedAt) {
        this(id, projectId, name, need, language, origin, state, StoryNature.FUNCTIONAL, createdAt, updatedAt);
    }

    public static Session start(UUID id, UUID projectId, Need need, String name, Instant now) {
        return start(id, projectId, need, name, StoryNature.FUNCTIONAL, now);
    }

    public static Session start(UUID id, UUID projectId, Need need, String name, StoryNature nature, Instant now) {
        String chosen = name == null || name.isBlank() ? need.defaultName() : name;
        return new Session(id, projectId, chosen, need, LanguageDetector.detect(need.text()), SessionOrigin.LOCAL,
                SessionState.QUESTIONING, nature, now, now);
    }

    /** Session créée depuis un ticket Jira (FR-046) : sans questionnaire, sa première version vient de l'import. */
    public static Session imported(UUID id, UUID projectId, Need need, String name, Instant now) {
        return imported(id, projectId, need, name, StoryNature.FUNCTIONAL, now);
    }

    public static Session imported(UUID id, UUID projectId, Need need, String name, StoryNature nature, Instant now) {
        String chosen = name == null || name.isBlank() ? need.defaultName() : name;
        return new Session(id, projectId, chosen.length() > MAX_NAME ? chosen.substring(0, MAX_NAME) : chosen, need,
                LanguageDetector.detect(need.text()), SessionOrigin.JIRA_IMPORT, SessionState.GENERATED, nature, now,
                now);
    }

    /**
     * Story reprise telle quelle d'un ticket Jira (026, R1) : sans questionnaire ni version, prête à
     * être rédigée ; même état qu'une session dont toutes les versions ont été supprimées.
     */
    public static Session importedAsIs(UUID id, UUID projectId, Need need, String name, Instant now) {
        return importedAsIs(id, projectId, need, name, StoryNature.FUNCTIONAL, now);
    }

    /** 030 (R10) : la nature est proposée d'après le type du ticket. */
    public static Session importedAsIs(UUID id, UUID projectId, Need need, String name, StoryNature nature,
            Instant now) {
        String chosen = name == null || name.isBlank() ? need.defaultName() : name.strip();
        return new Session(id, projectId, chosen.length() > MAX_NAME ? chosen.substring(0, MAX_NAME) : chosen, need,
                LanguageDetector.detect(need.text()), SessionOrigin.JIRA_IMPORT, SessionState.READY_TO_GENERATE,
                nature, now, now);
    }

    /** 030 (R11) : nature dite ou changée ; les versions ne changent pas (FR-010). */
    public Session withNature(StoryNature newNature, Instant now) {
        return new Session(id, projectId, name, need, language, origin, state, Objects.requireNonNull(newNature),
                createdAt, now);
    }

    /**
     * Nom tiré du besoin remplacé par le titre proposé à la première génération ; un nom choisi par
     * l'utilisateur est gardé.
     */
    public Session withProposedName(String title, Instant now) {
        if (title == null || title.isBlank() || !name.equals(need.defaultName())) {
            return this;
        }
        String proposed = title.strip();
        return rename(proposed.length() > MAX_NAME ? proposed.substring(0, MAX_NAME) : proposed, now);
    }

    /** 026 (R7) : besoin remplacé par le texte repris du ticket, pour une story encore sans version. */
    public Session withNeed(Need newNeed, Instant now) {
        return new Session(id, projectId, name, newNeed, LanguageDetector.detect(newNeed.text()), origin, state,
                nature, createdAt, now);
    }

    public Session rename(String newName, Instant now) {
        return new Session(id, projectId, newName, need, language, origin, state, nature, createdAt, now);
    }

    /** Déplacée vers un autre projet, avec ses versions (FR-004 de 002). */
    public Session movedTo(UUID newProjectId, Instant now) {
        return new Session(id, newProjectId, name, need, language, origin, state, nature, createdAt, now);
    }

    public Session withLanguage(Language newLanguage, Instant now) {
        if (state == SessionState.GENERATED) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED,
                    "La langue ne peut plus changer une fois la spécification générée.");
        }
        return new Session(id, projectId, name, need, newLanguage, origin, state, nature, createdAt, now);
    }

    public Session readyToGenerate(Instant now) {
        return withState(SessionState.READY_TO_GENERATE, now);
    }

    public Session generated(Instant now) {
        return withState(SessionState.GENERATED, now);
    }

    /** Une réponse ajoutée ou modifiée : la session est sauvegardée et repasse en questionnaire. */
    public Session answerChanged(Instant now) {
        return withState(SessionState.QUESTIONING, now);
    }

    /** 026 (R5) : questionnaire lancé sur une story reprise telle quelle. */
    public Session questioning(Instant now) {
        return withState(SessionState.QUESTIONING, now);
    }

    private Session withState(SessionState next, Instant now) {
        return new Session(id, projectId, name, need, language, origin, next, nature, createdAt, now);
    }

    private static String validName(String raw) {
        String value = raw == null ? "" : raw.strip();
        if (value.isEmpty() || value.length() > MAX_NAME) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Le nom doit faire entre 1 et 120 caractères.");
        }
        return value;
    }
}
