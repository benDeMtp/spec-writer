package fr.kawamind.infrastructure.llm;

import static org.assertj.core.api.Assertions.assertThat;

import fr.kawamind.domain.knowledge.ProjectKnowledge;
import fr.kawamind.domain.port.ConversationLlm;
import fr.kawamind.domain.session.Language;
import fr.kawamind.domain.session.StoryNature;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 030 (R6) : les cinq messages de rédaction commencent par la nature de la story. */
class UserMessagesNatureTest {

    static final String TECHNICAL = "<nature-story>TECHNICAL</nature-story>\n";
    static final String FUNCTIONAL = "<nature-story>FUNCTIONAL</nature-story>\n";

    @Test
    void lesCinqRedactionsPortentLaNatureEnTete() {
        ProjectKnowledge k = ProjectKnowledge.EMPTY;
        assertThat(UserMessages.generation("Migrer", Language.FR, List.of(), "", k, StoryNature.TECHNICAL))
                .startsWith(TECHNICAL);
        assertThat(UserMessages.edit("Migrer", Language.FR, List.of(), "# Spec", "Retire", "", k,
                StoryNature.TECHNICAL)).startsWith(TECHNICAL);
        assertThat(UserMessages.merge("Migrer", Language.FR, List.of(), "# A", "# B", "", k, StoryNature.TECHNICAL))
                .startsWith(TECHNICAL);
        assertThat(UserMessages.structure("Ticket", Language.FR, "", k, StoryNature.TECHNICAL)).startsWith(TECHNICAL);
        ConversationLlm.ReviseRequest revise = new ConversationLlm.ReviseRequest(Language.FR, "Migrer", List.of(),
                "# Spec", k, "", List.of(), List.of(), "", null, StoryNature.TECHNICAL);
        assertThat(UserMessages.revise(revise)).startsWith(TECHNICAL);
    }

    @Test
    void sansNatureLaStoryEstFonctionnelle() {
        assertThat(UserMessages.generation("Réserver", Language.FR, List.of(), "", ProjectKnowledge.EMPTY, null))
                .startsWith(FUNCTIONAL);
        ConversationLlm.ReviseRequest revise = new ConversationLlm.ReviseRequest(Language.FR, "Réserver", List.of(),
                "# Spec", ProjectKnowledge.EMPTY, "", List.of(), List.of(), "");
        assertThat(revise.nature()).isEqualTo(StoryNature.FUNCTIONAL);
        assertThat(UserMessages.revise(revise)).startsWith(FUNCTIONAL);
        assertThat(revise.withCorrection("x").nature()).isEqualTo(StoryNature.FUNCTIONAL);
    }
}
