-- 031 (research R4) : sprints actifs du projet, lus par l'API Agile de Jira à chaque synchronisation.

-- Sprints actifs du projet : remplacés en entier à chaque lecture réussie.
create table project_sprint (
    project_id text    not null references project (id) on delete cascade,
    sprint_id  integer not null,
    board_id   integer not null,
    name       text    not null check (length(name) between 1 and 255),
    start_at   text,
    end_at     text,
    primary key (project_id, sprint_id)
);

-- Tickets du projet planifiés dans un sprint actif.
create table ticket_sprint (
    project_id text    not null references project (id) on delete cascade,
    ticket_key text    not null,
    sprint_id  integer not null,
    primary key (project_id, ticket_key, sprint_id)
);

create index ticket_sprint_by_sprint on ticket_sprint (project_id, sprint_id);

-- Dernière lecture réussie des sprints : AVAILABLE, NO_AGILE ou NO_BOARD.
create table project_sprint_read (
    project_id text primary key references project (id) on delete cascade,
    outcome    text not null check (outcome in ('AVAILABLE', 'NO_AGILE', 'NO_BOARD')),
    read_at    text not null
);
