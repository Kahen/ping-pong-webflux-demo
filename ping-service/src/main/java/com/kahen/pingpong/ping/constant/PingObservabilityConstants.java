package com.kahen.pingpong.ping.constant;

import java.util.regex.Pattern;

public final class PingObservabilityConstants {

    public static final String ATTEMPTS_METRIC = "ping.attempts";
    public static final String ATTEMPTS_DESCRIPTION = "Ping scheduled attempt outcomes";
    public static final String OUTCOME_TAG = "outcome";
    public static final String EMPTY_VALUE = "none";
    public static final String LOG_FIELD_REPLACEMENT = "_";
    public static final String ATTEMPT_LOG_TEMPLATE =
            "event=ping_attempt event_id={} instance={} window={} outcome={} "
                    + "http_status={} target={} response={} error={}";
    public static final String SCHEDULER_TERMINATED_MESSAGE = "Ping scheduler terminated unexpectedly";
    public static final String SCHEDULER_TICK_DROPPED_MESSAGE =
            "Ping schedule tick dropped because the previous attempt is still running: tick={}";
    public static final Pattern UNSAFE_LOG_CHARACTERS = Pattern.compile("[\\r\\n\\t ]+");

    private PingObservabilityConstants() {
    }
}
