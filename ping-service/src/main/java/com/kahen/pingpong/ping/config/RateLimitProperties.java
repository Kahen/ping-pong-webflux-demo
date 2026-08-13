package com.kahen.pingpong.ping.config;

import com.kahen.pingpong.ping.constant.RateLimitConstants;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.file.Path;

@ConfigurationProperties(RateLimitConstants.CONFIGURATION_PREFIX)
public record RateLimitProperties(
        Path stateFile,
        int permitsPerSecond
) {
    public RateLimitProperties {
        if (stateFile == null) {
            throw new IllegalArgumentException(RateLimitConstants.CONFIGURATION_STATE_FILE_REQUIRED);
        }
        if (permitsPerSecond < 1) {
            throw new IllegalArgumentException(RateLimitConstants.CONFIGURATION_PERMITS_POSITIVE);
        }
    }
}
