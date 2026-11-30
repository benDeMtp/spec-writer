-- 026 (data-model) : texte complet du ticket repris tel quel, gardé à l'import et à chaque reprise
-- du texte ; nul pour les liens antérieurs et pour les imports avec rédaction.
alter table linked_jira_ticket add column imported_text text
    check (imported_text is null or length(imported_text) <= 100000);
