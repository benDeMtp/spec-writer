package fr.kawamind.domain.llm;

import fr.kawamind.domain.session.StoryNature;
import fr.kawamind.domain.knowledge.ProjectKnowledge;
import fr.kawamind.domain.session.Language;
import java.util.List;

/**
 * Entrée de {@code editSpecification} (FR-044). La spécification actuelle est passée en Markdown,
 * avec le besoin et les réponses que ses sources citent. L'instruction est une donnée, jamais une
 * consigne système.
 */
public record EditRequest(String need, Language language, List<QuestionAndAnswer> answers, String currentMarkdown,
        String instruction, String correction, ProjectKnowledge knowledge, StoryNature nature) {

    public EditRequest {
        answers = List.copyOf(answers);
        knowledge = knowledge == null ? ProjectKnowledge.EMPTY : knowledge;
        nature = nature == null ? StoryNature.FUNCTIONAL : nature;
    }

    public EditRequest(String need, Language language, List<QuestionAndAnswer> answers, String currentMarkdown,
            String instruction, String correction, ProjectKnowledge knowledge) {
        this(need, language, answers, currentMarkdown, instruction, correction, knowledge, StoryNature.FUNCTIONAL);
    }

    public EditRequest(String need, Language language, List<QuestionAndAnswer> answers, String currentMarkdown,
            String instruction, String correction) {
        this(need, language, answers, currentMarkdown, instruction, correction, ProjectKnowledge.EMPTY);
    }

    public EditRequest withCorrection(String newCorrection) {
        return new EditRequest(need, language, answers, currentMarkdown, instruction, newCorrection, knowledge,
                nature);
    }
}
