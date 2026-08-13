package com.kahen.pingpong.audit.constant;

public final class AuditServiceConstants {

    public static final String CONFIGURATION_PREFIX = "audit";
    public static final String TOPIC_REQUIRED = "audit.topic is required";
    public static final String GROUP_ID_REQUIRED = "audit.group-id is required";
    public static final String INVALID_SCHEMA_VERSION = "unsupported audit schema version";
    public static final String EVENT_ID_REQUIRED = "audit event ID is required";
    public static final String INSTANCE_ID_REQUIRED = "audit instance ID is required";
    public static final String OUTCOME_REQUIRED = "audit outcome is required";
    public static final String OCCURRED_AT_REQUIRED = "audit occurrence time is required";
    public static final String CONSUMED_LOG_TEMPLATE =
            "event=audit_consumed event_id={} inserted={} kafka_topic={} partition={} offset={}";
    public static final String PERSISTENCE_SQL = """
            INSERT INTO ping_attempt_audit (
                event_id, schema_version, instance_id, occurred_at, rate_limit_window,
                outcome, outbound_attempted, http_status, error_code,
                kafka_topic, kafka_partition, kafka_offset
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (event_id) DO NOTHING
            """;

    private AuditServiceConstants() {
    }
}
