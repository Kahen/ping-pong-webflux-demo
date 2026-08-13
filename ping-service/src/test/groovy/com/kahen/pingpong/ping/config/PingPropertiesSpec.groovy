package com.kahen.pingpong.ping.config

import spock.lang.Specification

import java.time.Duration

class PingPropertiesSpec extends Specification {

    private static final URI PONG = URI.create("http://localhost:8081")
    private static final Duration PERIOD = Duration.ofSeconds(1)
    private static final Duration OFFSET = Duration.ofMillis(100)
    private static final Duration TIMEOUT = Duration.ofMillis(800)

    def "accepts a complete valid configuration including a zero scheduler offset"() {
        expect:
        valid().instanceId() == "ping-1"
        new PingProperties("ping", PONG, PERIOD, Duration.ZERO, TIMEOUT).schedulerOffset().isZero()
    }

    def "rejects invalid configuration"() {
        when:
        action.call()

        then:
        def error = thrown(IllegalArgumentException)
        error.message.contains(property)

        where:
        property                | action
        "instance-id"           | { new PingProperties(null, PONG, PERIOD, OFFSET, TIMEOUT) }
        "instance-id"           | { new PingProperties(" ", PONG, PERIOD, OFFSET, TIMEOUT) }
        "pong-base-url"         | { new PingProperties("p", null, PERIOD, OFFSET, TIMEOUT) }
        "pong-base-url"         | { new PingProperties("p", URI.create("relative"), PERIOD, OFFSET, TIMEOUT) }
        "pong-base-url"         | { new PingProperties("p", URI.create("file:///tmp/pong"), PERIOD, OFFSET, TIMEOUT) }
        "period"                | { new PingProperties("p", PONG, null, OFFSET, TIMEOUT) }
        "period"                | { new PingProperties("p", PONG, Duration.ZERO, OFFSET, TIMEOUT) }
        "period"                | { new PingProperties("p", PONG, Duration.ofMillis(-1), OFFSET, TIMEOUT) }
        "scheduler-offset"      | { new PingProperties("p", PONG, PERIOD, null, TIMEOUT) }
        "scheduler-offset"      | { new PingProperties("p", PONG, PERIOD, Duration.ofMillis(-1), TIMEOUT) }
        "scheduler-offset"      | { new PingProperties("p", PONG, PERIOD, Duration.ofSeconds(1), TIMEOUT) }
        "request-timeout"       | { new PingProperties("p", PONG, PERIOD, OFFSET, null) }
        "request-timeout"       | { new PingProperties("p", PONG, PERIOD, OFFSET, Duration.ZERO) }
        "request-timeout"       | { new PingProperties("p", PONG, PERIOD, OFFSET, Duration.ofMillis(-1)) }
    }

    private static PingProperties valid() {
        new PingProperties("ping-1", PONG, PERIOD, OFFSET, TIMEOUT)
    }
}
