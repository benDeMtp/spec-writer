package fr.kawamind.application.exploration;

import fr.kawamind.application.knowledge.SessionKnowledge;
import fr.kawamind.domain.consent.ConsentPolicy;
import fr.kawamind.domain.consent.ConsentService;
import fr.kawamind.domain.exploration.Demand;
import fr.kawamind.domain.knowledge.Mentions;
import fr.kawamind.domain.knowledge.ProjectKnowledge;
import fr.kawamind.domain.llm.QuestionAndAnswer;
import fr.kawamind.domain.session.Session;
import java.util.List;

/**
 * Connaissance des opérations qui rédigent (025, research.md R1) : la sélection, puis l'exploration
 * des documents coupés ou sans place. Branchée sur la génération, la modification, la révision et
 * l'import Jira seulement ; les questions passent par la sélection seule. Sans accord pour Copilot,
 * rien n'est exploré : l'opération le refusera elle-même.
 *
 * <p>La demande est le besoin et les réponses ; l'instruction d'une modification n'en fait partie
 * que si elle désigne un document par @, pour qu'un tour de discussion ne relance pas l'exploration
 * (R8).
 */
public class ExploringKnowledge implements SessionKnowledge {

    private final SessionKnowledge select;
    private final ExploreKnowledge explore;
    private final ConsentPolicy consent;

    public ExploringKnowledge(SessionKnowledge select, ExploreKnowledge explore, ConsentPolicy consent) {
        this.select = select;
        this.explore = explore;
        this.consent = consent;
    }

    @Override
    public ProjectKnowledge forQuestions(Session session, List<QuestionAndAnswer> answers) {
        return select.forQuestions(session, answers);
    }

    @Override
    public ProjectKnowledge forSpecification(Session session, List<QuestionAndAnswer> answers) {
        return explored(session, answers, null, select.forSpecification(session, answers));
    }

    @Override
    public ProjectKnowledge forEdit(Session session, List<QuestionAndAnswer> answers, String instruction,
            String currentMarkdown) {
        return explored(session, answers, instruction, select.forEdit(session, answers, instruction, currentMarkdown));
    }

    private ProjectKnowledge explored(Session session, List<QuestionAndAnswer> answers, String instruction,
            ProjectKnowledge selected) {
        if (selected.toExplore().isEmpty() || session.projectId() == null
                || consent != null && !consent.isGranted(ConsentService.COPILOT)) {
            return selected;
        }
        String focus = instruction != null && Mentions.mayContain(instruction) ? instruction : null;
        Demand demand = Demand.of(session.need().text(), answers.stream().map(QuestionAndAnswer::answer).toList(),
                focus);
        return explore.apply(session.projectId(), selected, demand);
    }
}
