package fr.kawamind.application.settings;

import fr.kawamind.domain.port.SettingsRepository;

/**
 * Notifications du navigateur : sources mises à jour (017, US3, FR-016), désactivées par défaut ;
 * tickets en travail modifiés dans Jira (035, R5), activées par défaut. La permission du navigateur,
 * elle, est demandée par l'onglet.
 */
public class ManageNotifications {

    public record View(boolean sourceUpdates, boolean ticketChanges) {
    }

    private final SettingsRepository settings;

    public ManageNotifications(SettingsRepository settings) {
        this.settings = settings;
    }

    public View get() {
        return new View(settings.notificationsEnabled(), settings.ticketChangeNotificationsEnabled());
    }

    public View save(boolean sourceUpdates) {
        settings.saveNotificationsEnabled(sourceUpdates);
        return get();
    }

    /** Un réglage absent ({@code null}) reste inchangé. */
    public View save(Boolean sourceUpdates, Boolean ticketChanges) {
        if (sourceUpdates != null) {
            settings.saveNotificationsEnabled(sourceUpdates);
        }
        if (ticketChanges != null) {
            settings.saveTicketChangeNotificationsEnabled(ticketChanges);
        }
        return get();
    }
}
