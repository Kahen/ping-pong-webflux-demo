package com.kahen.pingpong.ping.config

import spock.lang.Specification

class AuditPropertiesSpec extends Specification {

    def "accepts valid enabled and disabled audit configuration"() {
        expect:
        new AuditProperties(enabled, "audit-topic", 8).enabled() == enabled

        where:
        enabled << [true, false]
    }

    def "rejects invalid audit configuration"() {
        when:
        new AuditProperties(true, topic, capacity)

        then:
        def error = thrown(IllegalArgumentException)
        error.message == expected

        where:
        topic   | capacity || expected
        null    | 1        || "ping.audit.topic is required"
        " "     | 1        || "ping.audit.topic is required"
        "topic" | 0        || "ping.audit.queue-capacity must be positive"
    }
}
