-- 034 : import tel quel d'un ticket par un agent, consigné au journal (reconstruction SQLite).
CREATE TABLE agent_access_log_new (
    id          TEXT PRIMARY KEY,
    at          TEXT NOT NULL,
    agent_name  TEXT NOT NULL CHECK (length(agent_name) BETWEEN 1 AND 80),
    operation   TEXT NOT NULL
        CHECK (operation IN ('LIST_PROJECTS', 'LIST_FEATURES', 'GET_FEATURE', 'SET_STATUS', 'SEARCH_KNOWLEDGE',
                             'NEXT_TASK', 'START_TASK', 'COMPLETE_TASK', 'RELEASE_TASK', 'IMPORT_TICKET')),
    project_id  TEXT REFERENCES project (id) ON DELETE SET NULL,
    session_id  TEXT REFERENCES session (id) ON DELETE SET NULL,
    old_status  TEXT CHECK (old_status IS NULL OR old_status IN ('DRAFT', 'READY', 'IN_PROGRESS', 'IMPLEMENTED')),
    new_status  TEXT CHECK (new_status IS NULL OR new_status IN ('DRAFT', 'READY', 'IN_PROGRESS', 'IMPLEMENTED')),
    task_key    TEXT
);
INSERT INTO agent_access_log_new (id, at, agent_name, operation, project_id, session_id, old_status, new_status,
                                  task_key)
    SELECT id, at, agent_name, operation, project_id, session_id, old_status, new_status, task_key
    FROM agent_access_log;
DROP TABLE agent_access_log;
ALTER TABLE agent_access_log_new RENAME TO agent_access_log;
CREATE INDEX agent_access_log_at ON agent_access_log (at DESC);
