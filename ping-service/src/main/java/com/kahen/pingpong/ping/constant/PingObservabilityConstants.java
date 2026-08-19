package com.kahen.pingpong.ping.constant;

import java.util.regex.Pattern;

public final class PingObservabilityConstants {

    public static final String ATTEMPTS_METRIC = "ping.attempts";
    public static final String ATTEMPTS_DESCRIPTION = "Ping scheduled attempt outcomes";
    public static final String OUTCOME_TAG = "outcome";
    public static final String EMPTY_VALUE = "none";
    public static final String LOG_FIELD_REPLACEMENT = "_";
    public static final String PERMIT_SEPARATOR = "/";
    public static final String ATTEMPT_LOG_TEMPLATE =
            "window={} event=ping_attempt instance={} outcome={} permit={} outbound={} "
                    + "http_status={} response={} error={} event_id={}";
    public static final String SCHEDULER_TERMINATED_MESSAGE = "Ping scheduler terminated unexpectedly";
    public static final String SCHEDULER_TICK_DROPPED_MESSAGE =
            "Ping schedule tick dropped because the previous attempt is still running: tick={}";
    public static final Pattern UNSAFE_LOG_CHARACTERS = Pattern.compile("[\\r\\n\\t ]+");

    private PingObservabilityConstants() {
    }
}
