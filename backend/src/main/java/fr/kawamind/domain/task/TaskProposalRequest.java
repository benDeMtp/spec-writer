package fr.kawamind.domain.task;

import fr.kawamind.domain.session.Language;
import fr.kawamind.domain.sources.Qualification;
import java.util.List;
import java.util.Objects;

/**
 * Données transmises au modèle pour proposer des tâches (015, R8) : la spécification (titre, résumé,
 * cas d'usage), les modules du périmètre s'il y en a, les tâches déjà suivies et les bornes. Ni
 * documents ni connaissance du projet : le découpage porte sur la spécification.
 */
public record TaskProposalRequest(Language language, String title, String summary, List<UseCaseRef> useCases,
        List<ModuleRef> modules, List<String> existingTitles, TaskProposal.Bounds bounds,
        List<RequirementRef> requirements, String details) {

    /** Cas d'usage cité par son code. */
    public record UseCaseRef(String code, String title, String goal) {
    }

    /** Module du périmètre (013) : nom, qualification, justification. */
    public record ModuleRef(String name, Qualification qualification, String justification) {
    }

    /** Exigence citée par son code (030, R9) : base du découpage d'une story sans use case ni module. */
    public record RequirementRef(String code, String statement) {
    }

    public TaskProposalRequest {
        Objects.requireNonNull(language);
        Objects.requireNonNull(bounds);
        useCases = List.copyOf(useCases);
        modules = List.copyOf(modules);
        existingTitles = List.copyOf(existingTitles);
        requirements = requirements == null ? List.of() : List.copyOf(requirements);
        details = details == null ? "" : details;
    }

    /** Sans exigences ni détails (avant 030). */
    public TaskProposalRequest(Language language, String title, String summary, List<UseCaseRef> useCases,
            List<ModuleRef> modules, List<String> existingTitles, TaskProposal.Bounds bounds) {
        this(language, title, summary, useCases, modules, existingTitles, bounds, List.of(), "");
    }

    /** Modules s'il y en a, sinon use cases s'il y en a, sinon exigences et détails (030, R9). */
    public TaskProposal.Basing basing() {
        return TaskProposal.Basing.of(!modules.isEmpty(), !useCases.isEmpty());
    }
}
