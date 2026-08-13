package com.kahen.pingpong.ping.audit

import com.kahen.pingpong.ping.config.AuditProperties
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import org.springframework.kafka.core.KafkaTemplate
import spock.lang.Specification
import tools.jackson.databind.json.JsonMapper

class AuditConfigurationSpec extends Specification {

    def "creates disabled and enabled publisher infrastructure"() {
        given:
        def configuration = new AuditConfiguration()
        def properties = new AuditProperties(true, "topic", 4)
        def executor = configuration.auditExecutor(properties)

        expect:
        configuration.disabledAttemptAuditPublisher().publish(null) == AuditPublishStatus.DISABLED
        configuration.kafkaAttemptAuditPublisher(Stub(KafkaTemplate), JsonMapper.shared(),
                properties, executor, new SimpleMeterRegistry()) instanceof KafkaAttemptAuditPublisher
        executor.threadNamePrefix == "kafka-audit-"

        cleanup:
        executor?.shutdown()
    }
}
