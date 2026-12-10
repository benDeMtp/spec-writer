-- 030 (research R2, R10) : nature de la story, fonctionnelle ou technique. L'existant est fonctionnel.
alter table session add column nature text not null default 'FUNCTIONAL'
    check (nature in ('FUNCTIONAL', 'TECHNICAL'));

-- Types de ticket Jira proposés comme stories techniques à l'import, réglés par projet.
-- Pas de ligne : aucun type, toute story importée est fonctionnelle.
create table project_technical_issue_type (
    project_id  text primary key references project (id) on delete cascade,
    -- tableau JSON de noms de types, tels que Jira les affiche
    issue_types text not null check (json_valid(issue_types)),
    updated_at  text not null
);
