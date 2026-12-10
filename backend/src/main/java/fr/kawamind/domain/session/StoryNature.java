package fr.kawamind.domain.session;

/**
 * Nature d'une story (030, R2). Une story fonctionnelle garde les règles de traçabilité du principe
 * II (au moins un use case, scénarios rattachés). Une story technique n'a pas besoin de use case
 * ni d'énoncé de story ; ses cas d'acceptation sont facultatifs.
 */
public enum StoryNature {
    FUNCTIONAL,
    TECHNICAL
}
