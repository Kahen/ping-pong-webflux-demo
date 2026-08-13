package com.kahen.pingpong.audit.messaging;

import com.kahen.pingpong.audit.constant.AuditServiceConstants;
import com.kahen.pingpong.audit.persistence.AttemptAuditRepository;
import com.kahen.pingpong.contract.audit.AttemptAuditEvent;
import com.kahen.pingpong.contract.constant.AuditContractConstants;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
public class AttemptAuditConsumer {

    private static final Logger LOGGER = LoggerFactory.getLogger(AttemptAuditConsumer.class);

    private final ObjectMapper objectMapper;
    private final AttemptAuditRepository repository;

    public AttemptAuditConsumer(ObjectMapper objectMapper, AttemptAuditRepository repository) {
        this.objectMapper = objectMapper;
        this.repository = repository;
    }

    @KafkaListener(topics = "${audit.topic}", groupId = "${audit.group-id}")
    public void consume(String payload,
                        @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
                        @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
                        @Header(KafkaHeaders.OFFSET) long offset) {
        AttemptAuditEvent event = objectMapper.readValue(payload, AttemptAuditEvent.class);
        validate(event);
        boolean inserted = repository.saveIfAbsent(event, topic, partition, offset);
        LOGGER.info(AuditServiceConstants.CONSUMED_LOG_TEMPLATE,
                event.eventId(), inserted, topic, partition, offset);
    }

    private static void validate(AttemptAuditEvent event) {
        if (event.schemaVersion() != AuditContractConstants.SCHEMA_VERSION) {
            throw new IllegalArgumentException(AuditServiceConstants.INVALID_SCHEMA_VERSION);
        }
        requireText(event.eventId(), AuditServiceConstants.EVENT_ID_REQUIRED);
        requireText(event.instanceId(), AuditServiceConstants.INSTANCE_ID_REQUIRED);
        requireText(event.outcome(), AuditServiceConstants.OUTCOME_REQUIRED);
        if (event.occurredAt() == null) {
            throw new IllegalArgumentException(AuditServiceConstants.OCCURRED_AT_REQUIRED);
        }
    }

    private static void requireText(String value, String error) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(error);
        }
    }
}
