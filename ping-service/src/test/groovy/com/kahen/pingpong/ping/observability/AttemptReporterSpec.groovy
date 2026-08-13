package com.kahen.pingpong.ping.observability

import com.kahen.pingpong.contract.audit.AttemptAuditEvent
import com.kahen.pingpong.ping.audit.AttemptAuditPublisher
import com.kahen.pingpong.ping.audit.AuditPublishStatus
import com.kahen.pingpong.ping.config.PingProperties
import com.kahen.pingpong.ping.service.AttemptOutcome
import com.kahen.pingpong.ping.service.AttemptResult
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import spock.lang.Specification

import java.time.Duration
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class AttemptReporterSpec extends Specification {

    def "records every outcome and safely cleans optional fields"() {
        given:
        def properties = new PingProperties("ping one", URI.create("http://localhost:8081"),
                Duration.ofSeconds(1), Duration.ZERO, Duration.ofMillis(800))
        def registry = new SimpleMeterRegistry()
        def events = []
        AttemptAuditPublisher publisher = { event ->
            events << event
            AuditPublishStatus.ENQUEUED
        }
        def reporter = new AttemptReporter(properties, registry, publisher,
                Clock.fixed(Instant.ofEpochSecond(200), ZoneOffset.UTC),
                { "event-${events.size()}".toString() })

        when:
        AttemptOutcome.values().eachWithIndex { outcome, index ->
            reporter.record(new AttemptResult(outcome, 100 + index,
                    index == 0 ? null : 200, index == 1 ? " " : "line one\nline two",
                    index == 2 ? null : "error text"))
        }

        then:
        AttemptOutcome.values().every { outcome ->
            registry.get("ping.attempts")
                    .tag("outcome", outcome.name().toLowerCase())
                    .counter().count() == 1
        }
        events.size() == AttemptOutcome.values().size()
        events.every { it.schemaVersion() == 1 && it.instanceId() == "ping one" && it.occurredAt().epochSecond == 200 }
        events.find { it.outcome() == "LOCAL_RATE_LIMITED" }.outboundAttempted() == false
        events.find { it.outcome() == "LOCAL_LIMITER_ERROR" }.outboundAttempted() == false
        events.findAll { !(it.outcome() in ["LOCAL_RATE_LIMITED", "LOCAL_LIMITER_ERROR"]) }
                .every { it.outboundAttempted() }
    }

    def "isolates an unexpected audit publisher failure from result reporting"() {
        given:
        def properties = new PingProperties("ping", URI.create("http://localhost:8081"),
                Duration.ofSeconds(1), Duration.ZERO, Duration.ofMillis(800))
        AttemptAuditPublisher publisher = Stub() {
            publish(_ as AttemptAuditEvent) >> { throw new IllegalStateException("audit-down") }
        }
        def reporter = new AttemptReporter(properties, new SimpleMeterRegistry(), publisher,
                Clock.systemUTC(), { "event-id" })

        when:
        reporter.record(new AttemptResult(AttemptOutcome.PONG_RESPONDED, 100, 200, "World", null))

        then:
        noExceptionThrown()
    }
}
