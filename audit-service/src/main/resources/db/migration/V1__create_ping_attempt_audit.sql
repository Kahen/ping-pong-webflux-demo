CREATE TABLE IF NOT EXISTS ping_attempt_audit (
    event_id VARCHAR(36) PRIMARY KEY,
    schema_version INTEGER NOT NULL,
    instance_id TEXT NOT NULL,
    occurred_at TIMESTAMP WITH TIME ZONE NOT NULL,
    rate_limit_window BIGINT NOT NULL,
    outcome VARCHAR(64) NOT NULL,
    outbound_attempted BOOLEAN NOT NULL,
    http_status INTEGER,
    error_code TEXT,
    kafka_topic VARCHAR(249) NOT NULL,
    kafka_partition INTEGER NOT NULL,
    kafka_offset BIGINT NOT NULL,
    persisted_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_ping_attempt_audit_instance_window
    ON ping_attempt_audit (instance_id, rate_limit_window);

CREATE INDEX IF NOT EXISTS idx_ping_attempt_audit_outcome
    ON ping_attempt_audit (outcome);
