-- 037 : retouches du texte d'un ticket repris tel quel (historique).
CREATE TABLE ticket_text_edit (
    id              TEXT PRIMARY KEY,
    session_id      TEXT NOT NULL REFERENCES session(id) ON DELETE CASCADE,
    at              TEXT NOT NULL,
    origin          TEXT NOT NULL CHECK (origin IN ('AI', 'MANUAL', 'INTERVIEW', 'JIRA')),
    before_text     TEXT NOT NULL CHECK (length(before_text) <= 100000),
    after_text      TEXT NOT NULL CHECK (length(after_text) BETWEEN 1 AND 100000),
    conversation_id TEXT,
    interview_id    TEXT
);
CREATE INDEX ticket_text_edit_session_at ON ticket_text_edit (session_id, at);

-- 037 : instantané du texte d'un ticket relu en séance (version 0).
ALTER TABLE interview_spec ADD COLUMN ticket_text TEXT CHECK (ticket_text IS NULL OR length(ticket_text) <= 100000);
