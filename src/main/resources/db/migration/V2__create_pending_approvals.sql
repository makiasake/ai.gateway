CREATE TABLE pending_approvals (
    id                UUID         PRIMARY KEY,
    trace_id          UUID         NOT NULL,
    tool_name         VARCHAR(128) NOT NULL,
    arguments_json    TEXT         NOT NULL,
    requested_by      VARCHAR(128) NOT NULL,
    status            VARCHAR(32)  NOT NULL,
    created_at        TIMESTAMPTZ  NOT NULL,
    decided_by        VARCHAR(128),
    decided_at        TIMESTAMPTZ,
    decision_comment  TEXT,
    execution_result  TEXT
);
CREATE INDEX idx_pending_approvals_status_created_at
    ON pending_approvals (status, created_at);