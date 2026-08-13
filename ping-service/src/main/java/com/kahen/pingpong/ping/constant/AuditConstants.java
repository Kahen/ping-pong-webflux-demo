package com.kahen.pingpong.ping.constant;

public final class AuditConstants {

    public static final String CONFIGURATION_PREFIX = "ping.audit";
    public static final String TOPIC_REQUIRED = "ping.audit.topic is required";
    public static final String QUEUE_CAPACITY_POSITIVE = "ping.audit.queue-capacity must be positive";
    public static final String PUBLISHER_THREAD_PREFIX = "kafka-audit-";
    public static final String AUDIT_METRIC = "ping.audit.events";
    public static final String AUDIT_METRIC_DESCRIPTION = "Best-effort Ping audit event outcomes";
    public static final String STATUS_TAG = "status";
    public static final String AUDIT_ENQUEUE_LOG_TEMPLATE =
            "event=audit_enqueue event_id={} status={}";
    public static final String AUDIT_PUBLISH_LOG_TEMPLATE =
            "event=audit_publish event_id={} status={} topic={} error={}";
    public static final String NO_ERROR = "none";

    private AuditConstants() {
    }
}
