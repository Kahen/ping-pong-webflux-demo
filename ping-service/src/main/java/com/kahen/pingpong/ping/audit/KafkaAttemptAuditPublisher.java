package com.kahen.pingpong.ping.audit;

import com.kahen.pingpong.contract.audit.AttemptAuditEvent;
import com.kahen.pingpong.ping.config.AuditProperties;
import com.kahen.pingpong.ping.constant.AuditConstants;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import tools.jackson.databind.ObjectMapper;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.RejectedExecutionException;

public final class KafkaAttemptAuditPublisher implements AttemptAuditPublisher {

    private static final Logger LOGGER = LoggerFactory.getLogger(KafkaAttemptAuditPublisher.class);

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final AuditProperties properties;
    private final ThreadPoolTaskExecutor executor;
    private final Map<AuditPublishStatus, Counter> counters = new EnumMap<>(AuditPublishStatus.class);

    public KafkaAttemptAuditPublisher(KafkaTemplate<String, String> kafkaTemplate,
                                      ObjectMapper objectMapper,
                                      AuditProperties properties,
                                      ThreadPoolTaskExecutor executor,
                                      MeterRegistry registry) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.properties = properties;
        this.executor = executor;
        for (AuditPublishStatus status : AuditPublishStatus.values()) {
            counters.put(status, Counter.builder(AuditConstants.AUDIT_METRIC)
                    .description(AuditConstants.AUDIT_METRIC_DESCRIPTION)
                    .tag(AuditConstants.STATUS_TAG, status.name().toLowerCase(Locale.ROOT))
                    .register(registry));
        }
    }

    @Override
    public AuditPublishStatus publish(AttemptAuditEvent event) {
        try {
            executor.execute(() -> send(event));
            increment(AuditPublishStatus.ENQUEUED);
            return AuditPublishStatus.ENQUEUED;
        } catch (RejectedExecutionException exception) {
            increment(AuditPublishStatus.DROPPED);
            LOGGER.warn(AuditConstants.AUDIT_PUBLISH_LOG_TEMPLATE, event.eventId(),
                    AuditPublishStatus.DROPPED, properties.topic(), exception.getClass().getSimpleName());
            return AuditPublishStatus.DROPPED;
        }
    }

    private void send(AttemptAuditEvent event) {
        try {
            String payload = objectMapper.writeValueAsString(event);
            kafkaTemplate.send(properties.topic(), event.eventId(), payload)
                    .whenComplete((result, error) -> {
                        if (error == null) {
                            increment(AuditPublishStatus.PUBLISHED);
                            LOGGER.debug(AuditConstants.AUDIT_PUBLISH_LOG_TEMPLATE, event.eventId(),
                                    AuditPublishStatus.PUBLISHED, properties.topic(), AuditConstants.NO_ERROR);
                        } else {
                            increment(AuditPublishStatus.FAILED);
                            LOGGER.warn(AuditConstants.AUDIT_PUBLISH_LOG_TEMPLATE, event.eventId(),
                                    AuditPublishStatus.FAILED, properties.topic(), error.getClass().getSimpleName());
                        }
                    });
        } catch (Exception exception) {
            increment(AuditPublishStatus.FAILED);
            LOGGER.warn(AuditConstants.AUDIT_PUBLISH_LOG_TEMPLATE, event.eventId(),
                    AuditPublishStatus.FAILED, properties.topic(), exception.getClass().getSimpleName());
        }
    }

    private void increment(AuditPublishStatus status) {
        counters.get(status).increment();
    }
}
