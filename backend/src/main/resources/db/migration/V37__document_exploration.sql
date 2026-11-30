-- 025 (research R8, R11, R12) : exploration des documents par des sous-agents.

-- Explorations réussies, réutilisées à document, demande, modèle et consigne identiques.
create table document_exploration (
    id                 text primary key,
    project_id         text not null references project (id) on delete cascade,
    document_ref       text not null check (length(document_ref) between 1 and 1000),
    content_hash       text not null,
    request_hash       text not null,
    model              text not null check (length(model) between 1 and 100),
    prompt_fingerprint text not null,
    passages           text not null,
    discarded          integer not null check (discarded >= 0),
    corrected_anchors  integer not null check (corrected_anchors >= 0),
    overflow           integer not null check (overflow >= 0),
    created_at         text not null,
    unique (project_id, document_ref, content_hash, request_hash, model, prompt_fingerprint)
);

create index document_exploration_by_age on document_exploration (project_id, created_at);

-- Qualifications faites sur ce poste (les qualifications livrées sont dans le jar).
create table model_qualification (
    model        text not null check (length(model) between 1 and 100),
    fingerprint  text not null,
    recall       real not null check (recall between 0 and 1),
    fidelity     real not null check (fidelity between 0 and 1),
    anchors      real not null check (anchors between 0 and 1),
    inventions   integer not null check (inventions >= 0),
    cases        integer not null check (cases >= 1),
    missed       text not null,
    qualified_at text not null,
    primary key (model, fingerprint)
);

-- Modèle d'exploration choisi ; nul : le modèle de la génération.
alter table copilot_settings add column exploration_model text;
