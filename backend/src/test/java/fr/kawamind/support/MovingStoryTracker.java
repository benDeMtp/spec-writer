package fr.kawamind.support;

import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.port.StoryTracker;
import fr.kawamind.domain.session.ImplementationStatus;
import fr.kawamind.domain.session.StatusMapping;
import fr.kawamind.domain.session.TrackerStatus;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Gestionnaire de tickets simulé (033) : chaque transition demandée, son résultat ou son refus. */
public class MovingStoryTracker implements StoryTracker {

    public final List<String> moves = new ArrayList<>();
    public final List<StatusMapping> mappings = new ArrayList<>();
    public TrackerStatus result;
    public DomainException failure;

    @Override
    public TrackerStatus read(UUID projectId, String issueKey) {
        return result;
    }

    @Override
    public TrackerStatus move(UUID projectId, String issueKey, ImplementationStatus target, StatusMapping mapping) {
        if (failure != null) {
            throw failure;
        }
        moves.add(issueKey + " " + target);
        mappings.add(mapping);
        return result;
    }
}
