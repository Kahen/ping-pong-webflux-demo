package com.kahen.pingpong.ping.constant;

import java.time.Duration;

public final class PingConfigurationConstants {

    public static final String PREFIX = "ping";
    public static final Duration MAXIMUM_SCHEDULER_OFFSET = Duration.ofSeconds(1);
    public static final String INSTANCE_ID_REQUIRED = "ping.instance-id must not be blank";
    public static final String PONG_BASE_URL_ABSOLUTE = "ping.pong-base-url must be absolute";
    public static final String PONG_BASE_URL_HTTP = "ping.pong-base-url must use http or https";
    public static final String PERIOD_POSITIVE = "ping.period must be positive";
    public static final String SCHEDULER_OFFSET_RANGE =
            "ping.scheduler-offset must be between zero and one second";
    public static final String REQUEST_TIMEOUT_POSITIVE = "ping.request-timeout must be positive";
    public static final String HTTP_SCHEME = "http";
    public static final String HTTPS_SCHEME = "https";

    private PingConfigurationConstants() {
    }
}
