package fr.kawamind.domain.sprint;

import java.time.Instant;

/**
 * Sprint actif d'un tableau Scrum (031, data-model).
 *
 * @param startAt début ; nul si Jira ne le donne pas
 * @param endAt   fin prévue ; nulle si Jira ne la donne pas
 */
public record Sprint(long id, long boardId, String name, Instant startAt, Instant endAt) {

    public Sprint {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Un sprint a un nom.");
        }
    }
}
