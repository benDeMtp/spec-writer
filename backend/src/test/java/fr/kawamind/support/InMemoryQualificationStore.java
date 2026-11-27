package fr.kawamind.support;

import fr.kawamind.domain.exploration.Qualification;
import fr.kawamind.domain.port.QualificationStore;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Qualifications livrées et locales, en mémoire (025). */
public class InMemoryQualificationStore implements QualificationStore {

    public final List<Qualification> all = new CopyOnWriteArrayList<>();

    @Override
    public List<Qualification> all() {
        return List.copyOf(all);
    }

    @Override
    public void saveLocal(Qualification qualification) {
        all.removeIf(q -> q.origin() == Qualification.Origin.LOCAL && q.model().equals(qualification.model())
                && q.fingerprint().equals(qualification.fingerprint()));
        all.add(qualification);
    }
}
