package fr.kawamind.application.agent;

import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import java.util.UUID;

/** Identifiant de story donné par un agent (034) : un UUID, sinon la feature est inconnue. */
final class Ids {

    private Ids() {
    }

    static UUID uuid(String raw) {
        try {
            return UUID.fromString(raw == null ? "" : raw.strip());
        } catch (IllegalArgumentException e) {
            throw new DomainException(ErrorCode.NOT_FOUND);
        }
    }
}
