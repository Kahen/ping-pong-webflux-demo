package com.kahen.pingpong.ping.config;

import com.kahen.pingpong.ping.constant.PingConfigurationConstants;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.net.URI;
import java.time.Duration;

@ConfigurationProperties(PingConfigurationConstants.PREFIX)
public record PingProperties(
        String instanceId,
        URI pongBaseUrl,
        Duration period,
        Duration schedulerOffset,
        Duration requestTimeout
) {
    public PingProperties {
        if (instanceId == null || instanceId.isBlank()) {
            throw new IllegalArgumentException(PingConfigurationConstants.INSTANCE_ID_REQUIRED);
        }
        if (pongBaseUrl == null || !pongBaseUrl.isAbsolute()) {
            throw new IllegalArgumentException(PingConfigurationConstants.PONG_BASE_URL_ABSOLUTE);
        }
        if (!PingConfigurationConstants.HTTP_SCHEME.equalsIgnoreCase(pongBaseUrl.getScheme())
                && !PingConfigurationConstants.HTTPS_SCHEME.equalsIgnoreCase(pongBaseUrl.getScheme())) {
            throw new IllegalArgumentException(PingConfigurationConstants.PONG_BASE_URL_HTTP);
        }
        if (period == null || period.isZero() || period.isNegative()) {
            throw new IllegalArgumentException(PingConfigurationConstants.PERIOD_POSITIVE);
        }
        if (schedulerOffset == null || schedulerOffset.isNegative()
                || schedulerOffset.compareTo(PingConfigurationConstants.MAXIMUM_SCHEDULER_OFFSET) >= 0) {
            throw new IllegalArgumentException(PingConfigurationConstants.SCHEDULER_OFFSET_RANGE);
        }
        if (requestTimeout == null || requestTimeout.isZero() || requestTimeout.isNegative()) {
            throw new IllegalArgumentException(PingConfigurationConstants.REQUEST_TIMEOUT_POSITIVE);
        }
    }
}
