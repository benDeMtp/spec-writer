package fr.kawamind.domain.port;

import fr.kawamind.domain.exploration.Qualification;
import java.util.List;

/**
 * Qualifications des modèles pour l'exploration (025, research.md R12) : celles livrées avec l'outil
 * et celles faites sur ce poste.
 */
public interface QualificationStore {

    List<Qualification> all();

    void saveLocal(Qualification qualification);
}
