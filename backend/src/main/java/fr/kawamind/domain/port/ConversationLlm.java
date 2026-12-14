package fr.kawamind.domain.port;

import fr.kawamind.domain.session.StoryNature;
import fr.kawamind.domain.sources.ModuleCorrection;
import fr.kawamind.domain.sources.PerimeterSnapshot;
import fr.kawamind.domain.conversation.CitedSource;
import fr.kawamind.domain.conversation.MessageRole;
import fr.kawamind.domain.conversation.NeedDraft;
import fr.kawamind.domain.conversation.TurnSource;
import fr.kawamind.domain.knowledge.ProjectKnowledge;
import fr.kawamind.domain.llm.DraftSpecification;
import fr.kawamind.domain.llm.QuestionAndAnswer;
import fr.kawamind.domain.session.Language;
import fr.kawamind.domain.sources.ModuleQualification;
import fr.kawamind.domain.sources.PerimeterAnalysis;
import java.util.List;
import java.util.function.Consumer;

/**
 * Agent conversationnel (010, 014 research R5) : chaque appel reçoit des données seulement ; les
 * consignes sont celles de l'outil. Erreurs en {@code DomainException} comme {@link LlmClient}.
 */
public interface ConversationLlm {

    /** Un tour de parole transmis comme historique. */
    record Exchange(MessageRole role, String text) {
    }

    /** Spécification discutée (011) : nom et version transmise, en tête des sources. */
    record Discussed(String name, int version) {
    }

    /**
     * Données d'un tour de l'agent (014, research R5). {@code sources} : celles déjà là au début du
     * tour (spécification discutée, documents désignés), numérotées ; les autres arrivent par les
     * outils. {@code memory} : résumé des échanges anciens (vide s'il n'y en a pas), avant
     * {@code history}, les récents. {@code screen} (028) : libellé de ce que la personne regarde
     * quand elle pose la question, ses éléments en tête des sources ; nul sans contexte d'écran.
     */
    record AgentRequest(Language language, String generalSheet, String memory, List<Exchange> history,
            String question, List<TurnSource> sources, List<String> notCompared, int searchesLeft,
            Discussed discussed, boolean perimeterAvailable, List<String> lastPerimeterTerms, String screen) {

        public AgentRequest {
            history = List.copyOf(history);
            sources = List.copyOf(sources);
            notCompared = List.copyOf(notCompared);
            lastPerimeterTerms = lastPerimeterTerms == null ? List.of() : List.copyOf(lastPerimeterTerms);
            screen = screen == null || screen.isBlank() ? null : screen.strip();
        }

        /** Sans contexte d'écran. */
        public AgentRequest(Language language, String generalSheet, String memory, List<Exchange> history,
                String question, List<TurnSource> sources, List<String> notCompared, int searchesLeft,
                Discussed discussed, boolean perimeterAvailable, List<String> lastPerimeterTerms) {
            this(language, generalSheet, memory, history, question, sources, notCompared, searchesLeft, discussed,
                    perimeterAvailable, lastPerimeterTerms, null);
        }
    }

    /**
     * Données de la qualification d'une analyse de périmètre (013, research.md R7) : la question,
     * l'échange récent et l'analyse, extraits compris.
     */
    record QualifyRequest(Language language, List<Exchange> history, String question, PerimeterAnalysis analysis) {
    }

    /** Échange et sources citées dans la conversation, pour rédiger un besoin (010, US2). */
    record DraftRequest(Language language, String generalSheet, String memory, List<Exchange> history,
            List<CitedSource> cited) {
    }

    /** Échanges anciens à résumer, avec le résumé précédent (vide au premier compactage). */
    record CompactRequest(Language language, String previous, List<Exchange> exchanges) {
    }

    /**
     * Tour de la discussion transmis pour une proposition (011) : {@code ref}
     * ({@code discussion:<conversation>#<numéro>}) sur les messages de l'utilisateur, qui peuvent
     * être cités ; nul sur les réponses de l'agent.
     */
    record DiscussionLine(MessageRole role, String text, String ref) {
    }

    /**
     * Données d'une nouvelle version proposée d'après la discussion (011, research.md R4) : version
     * courante, besoin et réponses, connaissance du projet, mémoire et échanges de la discussion,
     * sources qu'elle a citées.
     */
    record ReviseRequest(Language language, String need, List<QuestionAndAnswer> answers, String currentMarkdown,
            ProjectKnowledge knowledge, String memory, List<DiscussionLine> discussion, List<CitedSource> cited,
            String correction, PerimeterSnapshot perimeter, StoryNature nature) {

        public ReviseRequest {
            answers = List.copyOf(answers);
            discussion = List.copyOf(discussion);
            cited = List.copyOf(cited);
            knowledge = knowledge == null ? ProjectKnowledge.EMPTY : knowledge;
            nature = nature == null ? StoryNature.FUNCTIONAL : nature;
        }

        public ReviseRequest(Language language, String need, List<QuestionAndAnswer> answers, String currentMarkdown,
                ProjectKnowledge knowledge, String memory, List<DiscussionLine> discussion, List<CitedSource> cited,
                String correction, PerimeterSnapshot perimeter) {
            this(language, need, answers, currentMarkdown, knowledge, memory, discussion, cited, correction, perimeter,
                    StoryNature.FUNCTIONAL);
        }

        /** Sans périmètre analysé (013) : les modules ne se corrigent pas. */
        public ReviseRequest(Language language, String need, List<QuestionAndAnswer> answers, String currentMarkdown,
                ProjectKnowledge knowledge, String memory, List<DiscussionLine> discussion, List<CitedSource> cited,
                String correction) {
            this(language, need, answers, currentMarkdown, knowledge, memory, discussion, cited, correction, null);
        }

        public ReviseRequest withCorrection(String newCorrection) {
            return new ReviseRequest(language, need, answers, currentMarkdown, knowledge, memory, discussion, cited,
                    newCorrection, perimeter, nature);
        }
    }

    /**
     * {@code draft} est présent si {@code changed} ; sinon {@code reason} dit pourquoi rien ne change.
     * {@code perimeter} : qualifications de modules que la discussion a établies (013), même sans
     * autre changement.
     */
    record Revision(boolean changed, String reason, DraftSpecification draft, List<ModuleCorrection> perimeter) {

        public Revision {
            perimeter = perimeter == null ? List.of() : List.copyOf(perimeter);
        }

        public Revision(boolean changed, String reason, DraftSpecification draft) {
            this(changed, reason, draft, List.of());
        }
    }

    /** Données du relevé des changements discutés : version courante, mémoire et échanges (011). */
    record ChangesRequest(Language language, String currentMarkdown, String memory, List<DiscussionLine> discussion) {

        public ChangesRequest {
            discussion = List.copyOf(discussion);
        }
    }

    /** Qui a avancé un changement : la personne, ou l'agent sans confirmation de la personne. */
    enum ChangeOrigin {
        USER,
        AGENT
    }

    /** Changement de la spécification repéré dans la discussion, à confirmer par la personne. */
    record ChangeCandidate(String text, ChangeOrigin origin) {

        public static final int MAX_TEXT = 300;
        public static final int MAX_CHANGES = 10;
    }

    /**
     * Exécute {@code work} ; les appels qu'il fait sur ce fil transmettent à {@code reasoning} la
     * réflexion du modèle, au fil de l'eau, quand le modèle en donne une. Sans réflexion disponible,
     * {@code work} s'exécute simplement.
     */
    default void thinking(Consumer<String> reasoning, Runnable work) {
        work.run();
    }

    /**
     * Un tour de l'agent (014, research R5) : l'agent cherche et analyse le périmètre par les
     * {@code tools} du tour, autant que nécessaire dans leurs limites, puis rédige sa réponse en
     * Markdown en flux ; chaque morceau est passé à {@code deltas}. S'arrête dès que
     * {@link TurnTools#cancelled()} est vrai. Renvoie le texte complet (ou ce qui a été écrit).
     */
    String converse(AgentRequest request, TurnTools tools, Consumer<String> deltas);

    /**
     * Qualifie les modules d'une analyse de périmètre (013) : impacté, à vérifier ou non impacté,
     * avec une justification. Un module omis reste non qualifié ; aucun n'est retiré.
     */
    List<ModuleQualification> qualify(QualifyRequest request);

    /** Propose un besoin et des points établis ; rien n'est démarré. */
    NeedDraft draftNeed(DraftRequest request);

    /**
     * Résume les échanges anciens dans la mémoire de la conversation : faits établis, décisions,
     * questions ouvertes ; renvoie le nouveau résumé, qui remplace le précédent.
     */
    String compact(CompactRequest request);

    /**
     * Réécrit la spécification d'après la discussion : ne change que ce que la discussion a établi,
     * ou dit qu'elle n'a établi aucun changement (011, FR-007, FR-009).
     */
    Revision revise(ReviseRequest request);

    /**
     * Relève les changements de la spécification que la discussion a avancés, pour que la personne
     * coche ceux à intégrer avant la rédaction ; une liste vide si la discussion n'en avance aucun.
     */
    List<ChangeCandidate> changes(ChangesRequest request);
}
