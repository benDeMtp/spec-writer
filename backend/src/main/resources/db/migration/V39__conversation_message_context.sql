-- Contexte d'écran avec lequel un message de l'utilisateur est parti (028, FR-010).
-- NULL : aucun contexte (accueil, liste, contexte retiré). Une réponse de l'agent n'en a jamais.
-- context_ref : <session> (STORY), <session>@v<n> (VERSION), <clé Jira> (JIRA_ISSUE).
ALTER TABLE conversation_message ADD COLUMN context_kind TEXT NULL
    CHECK (context_kind IN ('STORY', 'VERSION', 'JIRA_ISSUE'));
ALTER TABLE conversation_message ADD COLUMN context_ref TEXT NULL;
ALTER TABLE conversation_message ADD COLUMN context_label TEXT NULL
    CHECK (context_label IS NULL OR length(context_label) BETWEEN 1 AND 200);
