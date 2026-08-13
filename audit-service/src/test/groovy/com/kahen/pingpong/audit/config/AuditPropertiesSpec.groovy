package com.kahen.pingpong.audit.config

import spock.lang.Specification

class AuditPropertiesSpec extends Specification {

    def "accepts valid audit configuration"() {
        expect:
        new AuditProperties("topic", "group") == new AuditProperties("topic", "group")
    }

    def "rejects missing configuration values"() {
        when:
        new AuditProperties(topic, group)

        then:
        def error = thrown(IllegalArgumentException)
        error.message == expected

        where:
        topic   | group   || expected
        null    | "group" || "audit.topic is required"
        " "     | "group" || "audit.topic is required"
        "topic" | null    || "audit.group-id is required"
        "topic" | " "     || "audit.group-id is required"
    }
}
