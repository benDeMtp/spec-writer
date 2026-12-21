package fr.kawamind.infrastructure.llm;

import dev.langchain4j.model.chat.request.ChatRequestParameters;
import dev.langchain4j.model.chat.request.ResponseFormat;
import dev.langchain4j.model.chat.request.ResponseFormatType;
import dev.langchain4j.model.chat.request.json.JsonArraySchema;
import dev.langchain4j.model.chat.request.json.JsonBooleanSchema;
import dev.langchain4j.model.chat.request.json.JsonEnumSchema;
import dev.langchain4j.model.chat.request.json.JsonIntegerSchema;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;
import dev.langchain4j.model.chat.request.json.JsonSchema;
import dev.langchain4j.model.chat.request.json.JsonSchemaElement;
import dev.langchain4j.model.chat.request.json.JsonStringSchema;
import fr.kawamind.domain.question.QuestionTheme;
import java.util.Arrays;
import java.util.List;

/**
 * Schémas JSON des réponses attendues (contracts/llm-port.md). Copilot les applique en mode strict :
 * toutes les propriétés sont requises et aucune autre n'est permise (StrictJsonSchema).
 */
final class LlmSchemas {

    private static final List<String> THEMES = Arrays.stream(QuestionTheme.values())
            .filter(t -> t != QuestionTheme.CONTRADICTION).map(Enum::name).toList();

    private static final JsonObjectSchema QUESTION = JsonObjectSchema.builder()
            .addProperty("theme", JsonEnumSchema.builder().enumValues(THEMES).build())
            .addStringProperty("label")
            .addStringProperty("rationale")
            .addProperty("suggestions", array(string()))
            .addStringProperty("defaultValue")
            .addProperty("dependsOnQuestionIds", array(string()))
            .build();

    static final ResponseFormat QUESTIONS = format("questions", JsonObjectSchema.builder()
            .addProperty("questions", array(QUESTION))
            .addProperty("contradictions", array(JsonObjectSchema.builder()
                    .addStringProperty("description")
                    .addStringProperty("questionLabel")
                    .build()))
            .addProperty("coveredThemes", array(JsonEnumSchema.builder().enumValues(THEMES).build()))
            .build());

    static final ResponseFormat REASSESS = format("reassess", JsonObjectSchema.builder()
            .addProperty("obsoleteQuestionIds", array(string()))
            .addProperty("newQuestions", array(QUESTION))
            .build());

    static final ResponseFormat SPECIFICATION = format("specification", specification(List.of(), true, false));

    /**
     * 011 : nouvelle version d'après la discussion, ou aucun changement établi et sa raison. Sans
     * écarts entre sources (016), ni points ouverts ni ancres (021) : avec eux, la grammaire compilée
     * de ce schéma dépasse la limite de Copilot (« compiled grammar is too large ») ; la révision
     * reprend ceux de la version discutée.
     */
    static final ResponseFormat REVISION = format("revision", JsonObjectSchema.builder()
            .addProperty("changed", JsonBooleanSchema.builder().build())
            .addStringProperty("reason")
            .addProperty("specification", specification(List.of("DISCUSSION"), false, true))
            .addProperty("perimeter", array(JsonObjectSchema.builder()
                    .addStringProperty("module")
                    .addProperty("qualification", JsonEnumSchema.builder()
                            .enumValues("IMPACTED", "TO_CHECK", "NOT_IMPACTED").build())
                    .addStringProperty("justification")
                    .build()))
            .build());

    /**
     * @param extraKinds sortes de source propres à l'opération (DISCUSSION pour une proposition)
     * @param sourceDeviations demander les écarts entre sources (016)
     * @param revision révision (021) : {@code fromCode} des hypothèses reprises, et points ouverts
     */
    private static JsonObjectSchema specification(List<String> extraKinds, boolean sourceDeviations,
            boolean revision) {
        List<String> kinds = new java.util.ArrayList<>(List.of("NEED_EXCERPT", "ANSWER", "ASSUMPTION",
                "PROJECT_CONTEXT", "JIRA_ISSUE", "DOC_PAGE", "ARCH_ELEMENT"));
        kinds.addAll(extraKinds);
        JsonObjectSchema.Builder out = JsonObjectSchema.builder()
            .addStringProperty("title")
            .addStringProperty("summary")
            .addStringProperty("details")
            .addProperty("useCases", array(JsonObjectSchema.builder()
                    .addStringProperty("title")
                    .addStringProperty("actor")
                    .addStringProperty("goal")
                    .addProperty("preconditions", array(string()))
                    .addProperty("nominalFlow", array(string()))
                    .addProperty("alternatives", array(string()))
                    .addProperty("source", JsonObjectSchema.builder()
                            .addEnumProperty("kind", kinds)
                            .addStringProperty("questionId")
                            .addStringProperty("excerpt")
                            .addStringProperty("ref")
                            .build())
                    .build()))
            .addProperty("scenarios", array(JsonObjectSchema.builder()
                    .addProperty("useCaseIndex", JsonIntegerSchema.builder().build())
                    .addStringProperty("title")
                    .addEnumProperty("kind", List.of("NOMINAL", "ERROR", "EDGE"))
                    .addStringProperty("asA")
                    .addProperty("given", array(string()))
                    .addProperty("when", array(string()))
                    .addProperty("then", array(string()))
                    .addProperty("assumption", JsonBooleanSchema.builder().build())
                    .build()))
            .addProperty("assumptions", array(assumption(revision)))
            .addProperty("requirements", array(JsonObjectSchema.builder()
                    .addEnumProperty("category", List.of("FUNCTIONAL", "TECHNICAL"))
                    .addStringProperty("statement")
                    .build()))
            .addProperty("adrDeviations", array(JsonObjectSchema.builder()
                    .addStringProperty("adrRef")
                    .addStringProperty("decision")
                    .addStringProperty("deviation")
                    .build()))
            // 015 (R9) : énoncé de story et découpage proposé d'une story trop large
            .addProperty("story", JsonObjectSchema.builder()
                    .addStringProperty("role")
                    .addStringProperty("capability")
                    .addStringProperty("benefit")
                    .addProperty("assumed", array(JsonEnumSchema.builder()
                            .enumValues("ROLE", "CAPABILITY", "BENEFIT").build()))
                    .build())
            .addProperty("splitProposal", array(string()));
        if (sourceDeviations) {
            // 016 (R8) : écarts entre une source de référence et une interprétation, cités par leurs références
            out.addProperty("sourceDeviations", array(JsonObjectSchema.builder()
                    .addStringProperty("referenceRef")
                    .addStringProperty("interpretationRef")
                    .addStringProperty("difference")
                    .addStringProperty("anchor")
                    .build()));
        }
        // 021 : la révision n'a ni points ouverts ni ancres (grammaire trop grande pour Copilot) ; le
        // code reprend ceux de la version de base (ProposeRevision.withBase)
        return out.build();
    }

    private static JsonObjectSchema assumption(boolean revision) {
        JsonObjectSchema.Builder out = JsonObjectSchema.builder()
                .addStringProperty("statement")
                .addEnumProperty("origin", List.of("SKIPPED_QUESTION", "TOOL_INFERENCE"))
                .addStringProperty("questionId");
        if (revision) {
            out.addStringProperty("fromCode");
        } else {
            // 021 (R1) : l'élément concerné, en chaîne courte (USE_CASE:1:4) pour ménager la grammaire
            out.addStringProperty("anchor");
        }
        return out.build();
    }

    /** Tickets proches retenus (feature 002, research.md R23). */
    static final ResponseFormat RELATED_ISSUES = format("related_issues", JsonObjectSchema.builder()
            .addProperty("related", array(JsonObjectSchema.builder()
                    .addStringProperty("key")
                    .addStringProperty("reason")
                    .build()))
            .build());

    /** Comparaison du besoin et d'un ticket (feature 002, research.md R23). */
    static final ResponseFormat ISSUE_COMPARISON = format("issue_comparison", JsonObjectSchema.builder()
            .addProperty("common", array(string()))
            .addProperty("different", array(string()))
            .addEnumProperty("suggestion", List.of("SAME", "DIFFERENT"))
            .build());

    /** Modules impactés et échanges supposés (feature 002, research.md R22). */
    static final ResponseFormat IMPACT = format("impact", JsonObjectSchema.builder()
            .addProperty("modules", array(string()))
            .addProperty("exchanges", array(JsonObjectSchema.builder()
                    .addStringProperty("from")
                    .addStringProperty("to")
                    .addStringProperty("reason")
                    .build()))
            .build());

    /** 015 : tâches proposées pour une spécification (contracts/llm-propose-tasks.md). */
    static final ResponseFormat TASKS = format("tasks", JsonObjectSchema.builder()
            .addProperty("tasks", array(JsonObjectSchema.builder()
                    .addStringProperty("title")
                    .addStringProperty("outcome")
                    .addEnumProperty("basisKind", List.of("MODULE", "USE_CASE", "NONE"))
                    .addStringProperty("basisRef")
                    .addProperty("dependsOn", array(JsonIntegerSchema.builder().build()))
                    .build()))
            .build());

    /** 025 : passages d'un document exploré (contracts/llm-exploration.md), vérifiés ensuite contre la source. */
    static final ResponseFormat EXPLORATION = format("exploration", JsonObjectSchema.builder()
            .addProperty("passages", array(JsonObjectSchema.builder()
                    .addIntegerProperty("section")
                    .addStringProperty("texte")
                    .build()))
            .addBooleanProperty("rienDePertinent")
            .build());

    /** Paramètres d'un appel avec un modèle choisi pour lui seul (025, research R6) ; nul : le modèle réglé. */
    static ChatRequestParameters params(ResponseFormat format, String model) {
        return model == null ? params(format) : ChatRequestParameters.builder().responseFormat(format).modelName(model).build();
    }

    private LlmSchemas() {
    }

    /** 013 : qualification des modules d'une analyse de périmètre. */
    static final ResponseFormat PERIMETER_QUALIFICATION = format("perimeter_qualification", JsonObjectSchema.builder()
            .addProperty("modules", array(JsonObjectSchema.builder()
                    .addStringProperty("id")
                    .addProperty("qualification", JsonEnumSchema.builder()
                            .enumValues("IMPACTED", "TO_CHECK", "NOT_IMPACTED").build())
                    .addStringProperty("justification")
                    .build()))
            .build());

    /** 011 : changements avancés par la discussion, à confirmer avant la rédaction. */
    static final ResponseFormat CHANGE_CANDIDATES = format("change_candidates", JsonObjectSchema.builder()
            .addProperty("changes", array(JsonObjectSchema.builder()
                    .addStringProperty("text")
                    .addProperty("origin", JsonEnumSchema.builder().enumValues("USER", "AGENT").build())
                    .build()))
            .build());

    /** 010 : besoin et points établis tirés d'une conversation. */
    static final ResponseFormat NEED_DRAFT = format("need_draft", JsonObjectSchema.builder()
            .addStringProperty("need")
            .addProperty("points", array(JsonObjectSchema.builder()
                    .addProperty("theme", JsonEnumSchema.builder().enumValues(THEMES).build())
                    .addStringProperty("question")
                    .addStringProperty("answer")
                    .addProperty("basis", JsonEnumSchema.builder().enumValues("USER", "SOURCE").build())
                    .addStringProperty("sourceRef")
                    .build()))
            .build());

    /** 037 : texte d'un ticket retouché, entier. */
    static final ResponseFormat TICKET_TEXT = format("ticket_text", JsonObjectSchema.builder()
            .addProperty("changed", JsonBooleanSchema.builder().build())
            .addStringProperty("text")
            .addStringProperty("summary")
            .build());

    /** 010 : nouvelle mémoire d'une conversation. */
    static final ResponseFormat COMPACT_MEMORY = format("compact_memory", JsonObjectSchema.builder()
            .addStringProperty("summary")
            .build());

    private static JsonSchemaElement string() {
        return JsonStringSchema.builder().build();
    }

    private static JsonSchemaElement array(JsonSchemaElement items) {
        return JsonArraySchema.builder().items(items).build();
    }

    /** Paramètres d'appel d'un AI Service : le schéma strict de la réponse (014, research R4). */
    static ChatRequestParameters params(ResponseFormat format) {
        return ChatRequestParameters.builder().responseFormat(format).build();
    }

    private static ResponseFormat format(String name, JsonObjectSchema root) {
        return ResponseFormat.builder().type(ResponseFormatType.JSON)
                .jsonSchema(JsonSchema.builder().name(name).rootElement(root).build()).build();
    }
}
