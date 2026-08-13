package com.kahen.pingpong.audit.config;

import com.kahen.pingpong.contract.constant.AuditContractConstants;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.TopicPartition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

@Configuration(proxyBeanMethods = false)
public class KafkaFailureConfiguration {

    private static final long RETRY_INTERVAL_MILLIS = 500L;
    private static final long RETRY_ATTEMPTS = 2L;

    @Bean
    CommonErrorHandler auditErrorHandler(KafkaTemplate<String, String> kafkaTemplate) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(
                kafkaTemplate,
                (record, exception) -> deadLetterPartition(record));
        return new DefaultErrorHandler(recoverer,
                new FixedBackOff(RETRY_INTERVAL_MILLIS, RETRY_ATTEMPTS));
    }

    static TopicPartition deadLetterPartition(ConsumerRecord<?, ?> record) {
        return new TopicPartition(record.topic() + AuditContractConstants.DEAD_LETTER_SUFFIX,
                record.partition());
    }
}
