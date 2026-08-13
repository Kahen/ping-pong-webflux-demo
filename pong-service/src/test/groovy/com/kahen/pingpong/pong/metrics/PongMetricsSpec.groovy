package com.kahen.pingpong.pong.metrics

import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import spock.lang.Specification

class PongMetricsSpec extends Specification {

    def "registers and increments every outcome counter"() {
        given:
        def registry = new SimpleMeterRegistry()
        def metrics = new PongMetrics(registry)

        when:
        PongMetrics.Outcome.values().each { metrics.increment(it) }

        then:
        PongMetrics.Outcome.values().every { outcome ->
            registry.get("pong.requests")
                    .tag("outcome", outcome.name().toLowerCase())
                    .counter().count() == 1
        }
    }
}
