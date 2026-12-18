CREATE TABLE governance_audit_log (
    id                   BIGSERIAL    PRIMARY KEY,
    trace_id             UUID         NOT NULL UNIQUE,
    created_at           TIMESTAMPTZ  NOT NULL,
    principal_id         VARCHAR(128) NOT NULL,
    role                 VARCHAR(64)  NOT NULL,
    requested_model      VARCHAR(128) NOT NULL,
    provider             VARCHAR(64)  NOT NULL,
    prompt_sha256        VARCHAR(64)  NOT NULL,
    response_sha256      VARCHAR(64),
    guardrails_triggered TEXT         NOT NULL DEFAULT '',
    prompt_tokens        INTEGER      NOT NULL DEFAULT 0,
    completion_tokens    INTEGER      NOT NULL DEFAULT 0,
    latency_ms           BIGINT       NOT NULL,
    policy_outcome       VARCHAR(32)  NOT NULL
);

CREATE INDEX idx_governance_audit_log_created_at ON governance_audit_log (created_at);
CREATE INDEX idx_governance_audit_log_principal_id ON governance_audit_log (principal_id);