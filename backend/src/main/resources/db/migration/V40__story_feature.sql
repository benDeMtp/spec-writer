-- 029 : la feature d'une story, retrouvée par l'Epic du ticket lié et donnée d'office à l'IA.

-- Feature d'une story (data-model.md, R4) : sans ligne, le mode est AUTO.
CREATE TABLE story_feature (
    session_id   TEXT PRIMARY KEY REFERENCES session (id) ON DELETE CASCADE,
    mode         TEXT NOT NULL CHECK (mode IN ('AUTO', 'CHOSEN', 'EXCLUDED')),
    state        TEXT NOT NULL CHECK (state IN ('FOUND', 'CHOSEN', 'EXCLUDED', 'AMBIGUOUS', 'NONE', 'UNREADABLE')),
    reason       TEXT CHECK (reason IS NULL OR reason IN ('NO_TICKET', 'NO_EPIC', 'EPIC_UNREADABLE', 'NO_PAGE',
                                                          'OTHER_HOST', 'PAGE_UNREADABLE',
                                                          'CONFLUENCE_NOT_CONFIGURED', 'JIRA_NOT_CONFIGURED')),
    epic_key     TEXT,
    epic_summary TEXT CHECK (epic_summary IS NULL OR length(epic_summary) <= 255),
    page_id      TEXT CHECK (page_id IS NULL OR (page_id <> '' AND page_id NOT GLOB '*[^0-9]*')),
    page_title   TEXT CHECK (page_title IS NULL OR length(page_title) <= 255),
    candidates   TEXT,
    checked_at   TEXT NOT NULL
);

-- Texte lu d'une page de feature, partagé par les stories d'un même Epic (R3, R8).
CREATE TABLE feature_page (
    project_id  TEXT NOT NULL REFERENCES project (id) ON DELETE CASCADE,
    page_id     TEXT NOT NULL CHECK (page_id <> '' AND page_id NOT GLOB '*[^0-9]*'),
    title       TEXT NOT NULL,
    version     INTEGER NOT NULL CHECK (version >= 1),
    updated_at  TEXT,
    sections    TEXT NOT NULL CHECK (length(sections) <= 600000),
    read_at     TEXT NOT NULL,
    verified_at TEXT NOT NULL,
    PRIMARY KEY (project_id, page_id)
);

-- Sorte de source « Feature » réglable (R5) : SQLite ne modifie pas un CHECK, la table est reconstruite.
CREATE TABLE project_source_reliability_new (
    project_id TEXT NOT NULL REFERENCES project (id) ON DELETE CASCADE,
    origin     TEXT NOT NULL CHECK (origin IN ('JIRA', 'ANTORA', 'DOCUMENTS', 'CONFLUENCE',
                                               'ARCHITECTURE', 'SPECIFICATIONS', 'FEATURE')),
    level      TEXT NOT NULL CHECK (level IN ('REFERENCE', 'INTERPRETATION', 'TO_CONFIRM')),
    PRIMARY KEY (project_id, origin)
);

INSERT INTO project_source_reliability_new (project_id, origin, level)
SELECT project_id, origin, level FROM project_source_reliability;

DROP TABLE project_source_reliability;

ALTER TABLE project_source_reliability_new RENAME TO project_source_reliability;

-- Question partie « sans contexte » (contexte retiré dans le panneau de l'agent, R9).
ALTER TABLE conversation_message ADD COLUMN context_withdrawn INTEGER NOT NULL DEFAULT 0
    CHECK (context_withdrawn IN (0, 1));
