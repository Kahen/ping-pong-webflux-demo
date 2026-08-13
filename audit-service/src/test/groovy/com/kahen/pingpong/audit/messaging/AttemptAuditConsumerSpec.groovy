package com.kahen.pingpong.audit.messaging

import com.kahen.pingpong.audit.persistence.AttemptAuditRepository
import com.kahen.pingpong.contract.audit.AttemptAuditEvent
import spock.lang.Specification
import tools.jackson.databind.ObjectMapper
import tools.jackson.databind.json.JsonMapper

import java.time.Instant

class AttemptAuditConsumerSpec extends Specification {

    def "deserializes validates and persists each valid event"() {
        given:
        AttemptAuditRepository repository = Mock()
        def consumer = new AttemptAuditConsumer(JsonMapper.shared(), repository)
        def payload = JsonMapper.shared().writeValueAsString(event())

        when:
        consumer.consume(payload, "topic", 1, 10)

        then:
        1 * repository.saveIfAbsent(event(), "topic", 1, 10) >> inserted
        noExceptionThrown()

        where:
        inserted << [true, false]
    }

    def "rejects invalid versioned event boundaries before persistence"() {
        given:
        ObjectMapper mapper = Stub() {
            readValue(_, AttemptAuditEvent) >> invalid
        }
        AttemptAuditRepository repository = Mock()
        def consumer = new AttemptAuditConsumer(mapper, repository)

        when:
        consumer.consume("{}", "topic", 1, 10)

        then:
        def error = thrown(IllegalArgumentException)
        error.message == expected
        0 * repository._

        where:
        invalid                                                                 || expected
        event(schemaVersion: 2)                                                 || "unsupported audit schema version"
        event(eventId: " ")                                                    || "audit event ID is required"
        event(instanceId: null)                                                 || "audit instance ID is required"
        event(outcome: "")                                                     || "audit outcome is required"
        event(occurredAt: null)                                                 || "audit occurrence time is required"
    }

    private static AttemptAuditEvent event(Map overrides = [:]) {
        new AttemptAuditEvent(
                overrides.getOrDefault("schemaVersion", 1) as int,
                overrides.getOrDefault("eventId", "event-1") as String,
                overrides.containsKey("instanceId") ? overrides.instanceId as String : "ping-1",
                overrides.containsKey("occurredAt") ? overrides.occurredAt as Instant : Instant.ofEpochSecond(100),
                100,
                overrides.getOrDefault("outcome", "PONG_RESPONDED") as String,
                true,
                200,
                "none")
    }
}
