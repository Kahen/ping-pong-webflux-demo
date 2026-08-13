package com.kahen.pingpong.audit.config;

import com.kahen.pingpong.audit.constant.AuditServiceConstants;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(AuditServiceConstants.CONFIGURATION_PREFIX)
public record AuditProperties(String topic, String groupId) {

    public AuditProperties {
        if (topic == null || topic.isBlank()) {
            throw new IllegalArgumentException(AuditServiceConstants.TOPIC_REQUIRED);
        }
        if (groupId == null || groupId.isBlank()) {
            throw new IllegalArgumentException(AuditServiceConstants.GROUP_ID_REQUIRED);
        }
    }
}
