package fr.kawamind.application.jira;

import fr.kawamind.domain.consent.ConsentPolicy;
import fr.kawamind.domain.consent.ConsentService;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.application.project.CurrentProject;
import fr.kawamind.domain.jira.JiraEndpoint;
import fr.kawamind.domain.port.ProjectRepository;
import fr.kawamind.domain.port.SecretStore;
import fr.kawamind.domain.port.SessionRepository;
import fr.kawamind.domain.port.SettingsRepository;
import fr.kawamind.domain.project.Project;
import fr.kawamind.domain.session.Session;
import fr.kawamind.domain.settings.JiraSettings;
import java.util.Optional;
import java.util.UUID;

/**
 * Accès au Jira configuré : réglages, jeton du trousseau et consentement {@code JIRA} (FR-024). Le
 * projet Jira est résolu en un point unique : la clé du projet de la session, sinon le projet par
 * défaut des réglages (FR-006 de 002).
 */
public class JiraAccess {

    /** Jira prêt à être appelé : adresse et jeton, projet Jira. */
    public record Target(JiraEndpoint endpoint, String projectKey) {

        Target inProject(String key) {
            return new Target(endpoint, key);
        }

        /** Clé du projet Jira, absente sans clé de projet ni clé par défaut (012, FR-016). */
        public String requireProject() {
            if (projectKey == null) {
                throw new DomainException(ErrorCode.JIRA_PROJECT_MISSING);
            }
            return projectKey;
        }

        public String issueUrl(String issueKey) {
            String base = endpoint.serverUrl();
            return (base.endsWith("/") ? base.substring(0, base.length() - 1) : base) + "/browse/" + issueKey;
        }
    }

    private final SettingsRepository settings;
    private final SecretStore secrets;
    private final ConsentPolicy consent;
    private final SessionRepository sessions;
    private final ProjectRepository projects;

    public JiraAccess(SettingsRepository settings, SecretStore secrets, ConsentPolicy consent, SessionRepository sessions,
            ProjectRepository projects) {
        this.settings = settings;
        this.secrets = secrets;
        this.consent = consent;
        this.sessions = sessions;
        this.projects = projects;
    }

    public boolean configured() {
        return settings.jira().isPresent();
    }

    /**
     * Projet relié à Jira (033, R6) : Jira configuré et une clé Jira effective. Ses stories liées
     * suivent leur ticket, ses stories non liées restent en brouillon.
     */
    public boolean linked(UUID projectId) {
        return configured() && effectiveProject(projects.find(projectId)) != null;
    }

    public boolean consented() {
        return consent.isGranted(ConsentService.JIRA);
    }

    /** Projet Jira des actions sur cette session : la clé de son projet, sinon le projet par défaut. */
    public String effectiveProject(Session session) {
        return effectiveProject(projects.find(session.projectId()));
    }

    /** {@link #require()}, dans le projet Jira de la session ; {@code NOT_FOUND} si elle n'existe pas. */
    public Target require(UUID sessionId) {
        Target target = require();
        Session session = sessions.find(sessionId).orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND));
        return target.inProject(effectiveProject(session));
    }

    /** Projet spec-writer d'une session ; {@code NOT_FOUND} si elle n'existe pas (024). */
    public UUID projectOf(UUID sessionId) {
        return sessions.find(sessionId).orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND)).projectId();
    }

    public Target require(Session session) {
        return require().inProject(effectiveProject(session));
    }

    /** {@link #target()}, dans le projet Jira du projet courant (recherche, FR-005). */
    public Optional<Target> targetForCurrentProject() {
        return target().map(t -> t.inProject(effectiveProject(Optional.of(CurrentProject.resolve(projects)))));
    }

    /** Projet Jira d'un projet : sa clé, sinon le projet par défaut ; {@code null} si Jira n'est pas configuré. */
    public String effectiveProject(Project project) {
        return effectiveProject(Optional.of(project));
    }

    private String effectiveProject(Optional<Project> project) {
        String defaultKey = settings.jira().map(JiraSettings::defaultProjectKey).orElse(null);
        return project.flatMap(p -> p.effectiveJiraProject(defaultKey)).orElse(defaultKey);
    }

    /** Vide si Jira n'est pas configuré ou si le jeton manque ; ne vérifie pas le consentement. */
    public Optional<Target> target() {
        Optional<JiraSettings> jira = settings.jira();
        if (jira.isEmpty()) {
            return Optional.empty();
        }
        JiraSettings j = jira.get();
        return secrets.get(SecretStore.JIRA_PAT)
                .map(token -> new Target(new JiraEndpoint(j.serverUrl(), token, j.caCertificatePath()), j.defaultProjectKey()));
    }

    /** Consentement d'abord, puis configuration : {@code CONSENT_REQUIRED} ou {@code JIRA_NOT_CONFIGURED}. */
    public Target require() {
        consent.requireGranted(ConsentService.JIRA);
        if (!configured()) {
            throw new DomainException(ErrorCode.JIRA_NOT_CONFIGURED);
        }
        return target().orElseThrow(() -> new DomainException(ErrorCode.JIRA_TOKEN_REJECTED));
    }
}
