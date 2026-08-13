package com.kahen.pingpong.ping.config

import spock.lang.Specification

import java.nio.file.Path

class RateLimitPropertiesSpec extends Specification {

    def "accepts a complete valid rate-limit configuration"() {
        expect:
        new RateLimitProperties(Path.of("state"), 2).permitsPerSecond() == 2
    }

    def "rejects invalid rate-limit configuration"() {
        when:
        action.call()

        then:
        def error = thrown(IllegalArgumentException)
        error.message.contains(property)

        where:
        property             | action
        "state-file"         | { new RateLimitProperties(null, 2) }
        "permits-per-second" | { new RateLimitProperties(Path.of("state"), 0) }
    }
}
