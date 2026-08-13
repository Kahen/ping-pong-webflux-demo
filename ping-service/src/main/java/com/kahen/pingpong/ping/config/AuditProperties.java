package com.kahen.pingpong.ping.config;

import com.kahen.pingpong.ping.constant.AuditConstants;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(AuditConstants.CONFIGURATION_PREFIX)
public record AuditProperties(
        boolean enabled,
        String topic,
        int queueCapacity
) {
    public AuditProperties {
        if (topic == null || topic.isBlank()) {
            throw new IllegalArgumentException(AuditConstants.TOPIC_REQUIRED);
        }
        if (queueCapacity < 1) {
            throw new IllegalArgumentException(AuditConstants.QUEUE_CAPACITY_POSITIVE);
        }
    }
}
