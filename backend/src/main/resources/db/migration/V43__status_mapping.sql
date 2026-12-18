-- 033 (research R1, R2) : correspondance des statuts d'une story avec les statuts Jira, par projet.
-- Pas de ligne : la catégorie du statut Jira décide (à faire → prête, en cours → en cours,
-- terminé → implémentée).
create table project_status_mapping (
    project_id  text primary key references project (id) on delete cascade,
    -- tableaux JSON ordonnés de noms de statuts, tels que Jira les affiche ; le premier est la cible
    ready       text not null,
    in_progress text not null,
    implemented text not null,
    updated_at  text not null
);

-- Dernier statut Jira lu du ticket d'une story liée (033, research R1, R5).
create table story_tracker_status (
    session_id text primary key references session (id) on delete cascade,
    issue_key  text not null,
    status     text not null,
    category   text,
    read_at    text not null
);
