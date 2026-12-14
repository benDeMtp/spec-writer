package fr.kawamind.domain.sprint;

/** Sprint actif d'un ticket ou d'une story, pour l'affichage et les filtres (031, research R7). */
public record SprintRef(long id, String name) {

    public static SprintRef of(Sprint sprint) {
        return new SprintRef(sprint.id(), sprint.name());
    }
}
