package com.kahen.pingpong.audit.config

import org.apache.kafka.clients.consumer.ConsumerRecord
import org.springframework.kafka.core.KafkaTemplate
import org.springframework.kafka.listener.DefaultErrorHandler
import spock.lang.Specification

class KafkaFailureConfigurationSpec extends Specification {

    def "configures bounded retry and dead-letter recovery"() {
        expect:
        new KafkaFailureConfiguration().auditErrorHandler(Stub(KafkaTemplate)) instanceof DefaultErrorHandler
        KafkaFailureConfiguration.deadLetterPartition(
                new ConsumerRecord("audit", 3, 1, "key", "value")).toString() == "audit.DLT-3"
    }
}
