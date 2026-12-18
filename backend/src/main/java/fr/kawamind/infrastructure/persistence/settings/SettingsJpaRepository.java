package fr.kawamind.infrastructure.persistence.settings;

import fr.kawamind.domain.port.SettingsRepository;
import fr.kawamind.domain.settings.CopilotSettings;
import fr.kawamind.domain.settings.EmbeddingSettings;
import fr.kawamind.infrastructure.persistence.project.AppSettingsEntity;
import fr.kawamind.domain.settings.JiraSettings;
import fr.kawamind.domain.settings.JiraTestResult;
import fr.kawamind.domain.settings.SecretPersistence;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import java.util.Optional;

@ApplicationScoped
public class SettingsJpaRepository implements SettingsRepository {

    @Inject
    EntityManager em;

    @Override
    @Transactional
    public CopilotSettings copilot() {
        CopilotSettingsEntity e = em.find(CopilotSettingsEntity.class, 1);
        if (e == null) {
            return CopilotSettings.initial();
        }
        return new CopilotSettings(e.connectedLogin, CopilotSettings.SubscriptionState.valueOf(e.subscriptionState),
                CopilotSettings.AuthMode.valueOf(e.authMode), e.model, e.availableModels, e.modelPreference,
                e.tokenExpiresAt, SecretPersistence.valueOf(e.secretPersistence), e.modelCapacities);
    }

    @Override
    @Transactional
    public void saveCopilot(CopilotSettings s) {
        CopilotSettingsEntity e = Optional.ofNullable(em.find(CopilotSettingsEntity.class, 1)).orElseGet(CopilotSettingsEntity::new);
        e.connectedLogin = s.connectedLogin();
        e.subscriptionState = s.subscriptionState().name();
        e.authMode = s.authMode().name();
        e.model = s.model();
        e.availableModels = s.availableModels();
        e.modelPreference = s.modelPreference();
        e.tokenExpiresAt = s.tokenExpiresAt();
        e.secretPersistence = s.secretPersistence().name();
        e.modelCapacities = s.capacities();
        em.merge(e);
    }

    @Override
    @Transactional
    public Optional<JiraSettings> jira() {
        JiraSettingsEntity e = em.find(JiraSettingsEntity.class, 1);
        if (e == null) {
            return Optional.empty();
        }
        JiraSettings.LastTest last = e.lastTestResult == null ? null
                : new JiraSettings.LastTest(e.lastTestAt, JiraTestResult.valueOf(e.lastTestResult));
        return Optional.of(new JiraSettings(e.enabled, e.serverUrl, e.defaultProjectKey, e.caCertificatePath,
                e.serverVersion, last, SecretPersistence.valueOf(e.secretPersistence), e.insecureHttp));
    }

    @Override
    @Transactional
    public void saveJira(JiraSettings s) {
        JiraSettingsEntity e = Optional.ofNullable(em.find(JiraSettingsEntity.class, 1)).orElseGet(JiraSettingsEntity::new);
        e.enabled = s.enabled();
        e.serverUrl = s.serverUrl();
        e.defaultProjectKey = s.defaultProjectKey();
        e.caCertificatePath = s.caCertificatePath();
        e.serverVersion = s.serverVersion();
        e.lastTestAt = s.lastTest() == null ? null : s.lastTest().at();
        e.lastTestResult = s.lastTest() == null ? null : s.lastTest().result().name();
        e.secretPersistence = s.secretPersistence().name();
        e.insecureHttp = s.insecureHttp();
        em.merge(e);
    }

    @Override
    @Transactional
    public void deleteJira() {
        JiraSettingsEntity e = em.find(JiraSettingsEntity.class, 1);
        if (e != null) {
            em.remove(e);
        }
    }

    @Override
    @Transactional
    public EmbeddingSettings embedding() {
        AppSettingsEntity e = em.find(AppSettingsEntity.class, 1);
        if (e == null) {
            return EmbeddingSettings.DEFAULT;
        }
        return new EmbeddingSettings(e.embeddingModelFolder,
                e.embeddingPooling == null ? null : EmbeddingSettings.Pooling.valueOf(e.embeddingPooling),
                e.embeddingQueryPrefix, e.embeddingPassagePrefix);
    }

    @Override
    @Transactional
    public void saveEmbedding(EmbeddingSettings s) {
        AppSettingsEntity e = Optional.ofNullable(em.find(AppSettingsEntity.class, 1)).orElseGet(AppSettingsEntity::new);
        e.embeddingModelFolder = s.folder();
        e.embeddingPooling = s.pooling().name();
        e.embeddingQueryPrefix = s.queryPrefix();
        e.embeddingPassagePrefix = s.passagePrefix();
        em.merge(e);
    }

    @Override
    @Transactional
    public String browser() {
        AppSettingsEntity e = em.find(AppSettingsEntity.class, 1);
        return e == null ? null : e.browser;
    }

    @Override
    @Transactional
    public void saveBrowser(String browserId) {
        AppSettingsEntity e = Optional.ofNullable(em.find(AppSettingsEntity.class, 1)).orElseGet(AppSettingsEntity::new);
        e.browser = browserId;
        em.merge(e);
    }

    @Override
    @Transactional
    public boolean notificationsEnabled() {
        AppSettingsEntity e = em.find(AppSettingsEntity.class, 1);
        return e != null && e.notifySourceUpdates;
    }

    @Override
    @Transactional
    public void saveNotificationsEnabled(boolean enabled) {
        AppSettingsEntity e = Optional.ofNullable(em.find(AppSettingsEntity.class, 1)).orElseGet(AppSettingsEntity::new);
        e.notifySourceUpdates = enabled;
        em.merge(e);
    }

    @Override
    @Transactional
    public boolean ticketChangeNotificationsEnabled() {
        AppSettingsEntity e = em.find(AppSettingsEntity.class, 1);
        return e == null || e.notifyTicketChanges;
    }

    @Override
    @Transactional
    public void saveTicketChangeNotificationsEnabled(boolean enabled) {
        AppSettingsEntity e = Optional.ofNullable(em.find(AppSettingsEntity.class, 1)).orElseGet(AppSettingsEntity::new);
        e.notifyTicketChanges = enabled;
        em.merge(e);
    }
}
