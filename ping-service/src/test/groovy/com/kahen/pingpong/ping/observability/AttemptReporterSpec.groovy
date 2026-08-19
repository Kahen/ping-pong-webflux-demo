package com.kahen.pingpong.ping.observability

import com.kahen.pingpong.contract.audit.AttemptAuditEvent
import com.kahen.pingpong.ping.audit.AttemptAuditPublisher
import com.kahen.pingpong.ping.audit.AuditPublishStatus
import com.kahen.pingpong.ping.config.PingProperties
import com.kahen.pingpong.ping.service.AttemptOutcome
import com.kahen.pingpong.ping.service.AttemptResult
import ch.qos.logback.classic.Logger
import ch.qos.logback.core.read.ListAppender
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import org.slf4j.LoggerFactory
import spock.lang.Specification

import java.time.Duration
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class AttemptReporterSpec extends Specification {

    def logger = LoggerFactory.getLogger(AttemptReporter) as Logger
    def appender = new ListAppender()

    def setup() {
        appender.start()
        logger.addAppender(appender)
    }

    def cleanup() {
        logger.detachAppender(appender)
        appender.stop()
    }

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
                    index == 4 ? null : Math.min(index + 1, 2), index == 4 ? null : 2,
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
        appender.list*.formattedMessage.contains(
                "window=100 event=ping_attempt instance=ping_one outcome=PONG_RESPONDED permit=1/2 outbound=true " +
                        "http_status=none response=line_one_line_two error=error_text event_id=event-0")
        appender.list*.formattedMessage.any {
            it.startsWith("window=102 event=ping_attempt instance=ping_one outcome=PONG_THROTTLED permit=2/2 outbound=true ")
                    && it.contains("response=none")
        }
        appender.list*.formattedMessage.any {
            it.startsWith("window=104 event=ping_attempt instance=ping_one outcome=LOCAL_LIMITER_ERROR permit=none ")
        }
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
        reporter.record(new AttemptResult(AttemptOutcome.PONG_RESPONDED, 100, 1, 2, 200, "World", null))

        then:
        noExceptionThrown()
    }
}
