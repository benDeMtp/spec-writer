package fr.kawamind.application.session;

import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.port.ClockPort;
import fr.kawamind.domain.port.ProjectRepository;
import fr.kawamind.domain.port.StatusMappingRepository;
import fr.kawamind.domain.port.TaskWorkflowRepository;
import fr.kawamind.domain.session.StatusMapping;
import fr.kawamind.domain.task.KnownStatus;
import fr.kawamind.domain.task.StatusName;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * Rubrique « Statuts de la story dans Jira » des réglages du projet (033, US3) : les statuts Jira
 * associés à chaque statut d'une story, proposés parmi les statuts connus de l'index. Enregistrer ou
 * retirer le réglage réconcilie les stories liées du projet.
 */
public class ManageStatusMapping {

    /** Le réglage (listes vides sans réglage) et les statuts proposés ; un statut réglé absent de l'index y est ajouté. */
    public record View(List<String> ready, List<String> inProgress, List<String> implemented, boolean configured,
            List<KnownStatus> known) {
    }

    private final ProjectRepository projects;
    private final StatusMappingRepository mappings;
    private final TaskWorkflowRepository workflows;
    private final Consumer<UUID> reconcile;
    private final ClockPort clock;

    public ManageStatusMapping(ProjectRepository projects, StatusMappingRepository mappings,
            TaskWorkflowRepository workflows, Consumer<UUID> reconcile, ClockPort clock) {
        this.projects = projects;
        this.mappings = mappings;
        this.workflows = workflows;
        this.reconcile = reconcile;
        this.clock = clock;
    }

    public View view(UUID projectId) {
        requireProject(projectId);
        return view(projectId, mappings.find(projectId).orElse(StatusMapping.NONE));
    }

    public View save(UUID projectId, List<String> ready, List<String> inProgress, List<String> implemented) {
        requireProject(projectId);
        StatusMapping mapping = StatusMapping.of(ready, inProgress, implemented);
        mappings.save(projectId, mapping, clock.now());
        reconcile.accept(projectId);
        return view(projectId, mapping);
    }

    public void remove(UUID projectId) {
        requireProject(projectId);
        mappings.delete(projectId);
        reconcile.accept(projectId);
    }

    private View view(UUID projectId, StatusMapping mapping) {
        List<KnownStatus> known = new ArrayList<>(workflows.knownStatuses(projectId));
        Stream.of(mapping.ready(), mapping.inProgress(), mapping.implemented()).flatMap(List::stream).forEach(name -> {
            if (known.stream().noneMatch(k -> StatusName.same(k.name(), name))) {
                known.add(new KnownStatus(name, null, false));
            }
        });
        return new View(mapping.ready(), mapping.inProgress(), mapping.implemented(), mapping.configured(), known);
    }

    private void requireProject(UUID projectId) {
        if (projects.find(projectId).isEmpty()) {
            throw new DomainException(ErrorCode.PROJECT_NOT_FOUND);
        }
    }
}
