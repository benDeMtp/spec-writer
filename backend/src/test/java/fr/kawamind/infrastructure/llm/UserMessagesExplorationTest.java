package fr.kawamind.infrastructure.llm;

import static org.assertj.core.api.Assertions.assertThat;

import fr.kawamind.domain.exploration.Exploration;
import fr.kawamind.domain.exploration.Passage;
import fr.kawamind.domain.knowledge.KnowledgeKind;
import fr.kawamind.domain.knowledge.ProjectKnowledge;
import fr.kawamind.domain.knowledge.Provenance;
import fr.kawamind.domain.knowledge.SourceOrigin;
import fr.kawamind.domain.session.Language;
import java.util.List;
import org.junit.jupiter.api.Test;

/** T018 (025, contracts/llm-exploration.md) : un document exploré est transmis par ses passages. */
class UserMessagesExplorationTest {

    @Test
    void unDocumentExploreEstTransmisParSesPassagesAvecSaProvenance() {
        ProjectKnowledge.Entry entry = new ProjectKnowledge.Entry(KnowledgeKind.DOC_SECTION, null, "joint:Regles.docx",
                0, "Règles", null, false, "le commercial est alerté < 1 h", "h", null, true,
                Provenance.of(SourceOrigin.ATTACHMENT, null));
        Exploration x = Exploration.of("joint:Regles.docx", "Règles", null,
                List.of(new Passage(10, "Règles — Conflits d'agenda", "le commercial est alerté < 1 h")), 0, 0);
        ProjectKnowledge k = new ProjectKnowledge("", null, List.of(entry), List.of(), List.of(), List.of())
                .withExplorations(List.of(x));

        String out = UserMessages.generation("Rendez-vous", Language.FR, List.of(), "", k, null);

        assertThat(out).contains("<document ref=\"joint:Regles.docx\" titre=\"Règles\" designe=\"oui\""
                + " lecture=\"extraction-ciblee\">\n<provenance source=\"document-joint\" maj=\"inconnue\"/>\n"
                + "<passage section=\"joint:Regles.docx#10\" titre=\"Règles — Conflits d'agenda\">"
                + "le commercial est alerté &lt; 1 h</passage>\n</document>");
    }

    @Test
    void unDocumentNonExploreResteEntier() {
        ProjectKnowledge.Entry entry = new ProjectKnowledge.Entry(KnowledgeKind.DOC_SECTION, null, "docs:s/a.docx", 0,
                "A", null, false, "Texte entier.", "h");
        String out = UserMessages.generation("Besoin", Language.FR, List.of(), "",
                new ProjectKnowledge("", null, List.of(entry), List.of(), List.of(), List.of()), null);
        assertThat(out).contains("<document ref=\"docs:s/a.docx\" titre=\"A\">\nTexte entier.\n</document>")
                .doesNotContain("extraction-ciblee");
    }
}
