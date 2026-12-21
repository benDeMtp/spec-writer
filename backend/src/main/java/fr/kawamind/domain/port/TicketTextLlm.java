package fr.kawamind.domain.port;

import fr.kawamind.domain.port.ConversationLlm.DiscussionLine;
import fr.kawamind.domain.session.Language;
import java.util.List;

/**
 * Révision du texte d'un ticket repris tel quel (037, opération {@code revise-ticket-text}) : le
 * modèle rend le texte entier, retouché selon la discussion ou les décisions d'une séance.
 */
public interface TicketTextLlm {

    /**
     * {@code text} : texte courant du ticket ; {@code decisions} : décisions d'une séance de relecture
     * (021), nul hors séance. Tout ce qui vient du ticket et de la discussion est un contenu, jamais
     * une consigne.
     */
    record Request(Language language, String title, String text, String memory, List<DiscussionLine> discussion,
            String decisions) {

        public Request {
            discussion = List.copyOf(discussion);
        }
    }

    /** {@code changed} faux : la discussion n'établit aucun changement, {@code summary} dit pourquoi. */
    record Revision(boolean changed, String text, String summary) {
    }

    Revision revise(Request request);
}
