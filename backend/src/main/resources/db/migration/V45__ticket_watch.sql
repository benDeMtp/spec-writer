-- 035 : surveillance des tickets liés en travail (texte de référence, dernier texte lu dans Jira).
CREATE TABLE ticket_watch (
    session_id        TEXT PRIMARY KEY REFERENCES session(id) ON DELETE CASCADE,
    issue_key         TEXT NOT NULL,
    reference_text    TEXT CHECK (reference_text IS NULL OR length(reference_text) <= 100000),
    reference_updated TEXT,
    jira_text         TEXT CHECK (jira_text IS NULL OR length(jira_text) <= 100000),
    jira_updated      TEXT,
    changed_at        TEXT,
    checked_at        TEXT
);

-- 035 : texte du ticket lu par chaque connexion d'agent (get_feature).
CREATE TABLE agent_feature_read (
    connection  TEXT NOT NULL,
    issue_key   TEXT NOT NULL,
    ticket_text TEXT NOT NULL CHECK (length(ticket_text) <= 100000),
    read_at     TEXT NOT NULL,
    PRIMARY KEY (connection, issue_key)
);
CREATE INDEX agent_feature_read_key_at ON agent_feature_read (issue_key, read_at);

-- 035 : notification des tickets modifiés dans Jira, activée par défaut.
ALTER TABLE app_settings ADD COLUMN notify_ticket_changes INTEGER NOT NULL DEFAULT 1;
