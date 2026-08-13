package com.kahen.pingpong.ping.audit

import com.kahen.pingpong.contract.audit.AttemptAuditEvent
import com.kahen.pingpong.ping.config.AuditProperties
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import org.springframework.kafka.core.KafkaTemplate
import org.springframework.kafka.support.SendResult
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor
import spock.lang.Specification
import spock.util.concurrent.PollingConditions
import tools.jackson.databind.ObjectMapper
import tools.jackson.databind.json.JsonMapper

import java.time.Instant
import java.util.concurrent.CompletableFuture
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicReference

class KafkaAttemptAuditPublisherSpec extends Specification {

    def "enqueues and asynchronously publishes a serialized audit event"() {
        given:
        def sentKey = new AtomicReference<String>()
        def sentPayload = new AtomicReference<String>()
        KafkaTemplate<String, String> template = Stub() {
            send("topic", _ as String, _ as String) >> { arguments ->
                sentKey.set(arguments[1] as String)
                sentPayload.set(arguments[2] as String)
                CompletableFuture.completedFuture(Stub(SendResult))
            }
        }
        def registry = new SimpleMeterRegistry()
        def executor = executor()
        def publisher = new KafkaAttemptAuditPublisher(template, JsonMapper.shared(), properties(), executor, registry)
        def event = event()

        when:
        def status = publisher.publish(event)

        then:
        status == AuditPublishStatus.ENQUEUED
        registry.get("ping.audit.events").tag("status", "enqueued").counter().count() == 1
        new PollingConditions(timeout: 2).eventually {
            assert sentKey.get() == "event-1"
            assert sentPayload.get().contains('"outcome":"PONG_RESPONDED"')
            assert registry.get("ping.audit.events").tag("status", "published").counter().count() == 1
        }

        cleanup:
        executor?.shutdown()
    }

    def "contains serialization and asynchronous Kafka failures inside the audit worker"() {
        given:
        KafkaTemplate<String, String> template = Stub() {
            send(_, _, _) >> CompletableFuture.failedFuture(new IOException("broker-down"))
        }
        ObjectMapper mapper = Stub() {
            writeValueAsString(_) >>> [{ throw new IllegalArgumentException("bad-json") }, "{}"]
        }
        def executor = executor()
        def registry = new SimpleMeterRegistry()
        def publisher = new KafkaAttemptAuditPublisher(template, mapper, properties(), executor, registry)

        when:
        def first = publisher.publish(event())
        def second = publisher.publish(event())

        then:
        first == AuditPublishStatus.ENQUEUED
        second == AuditPublishStatus.ENQUEUED
        new PollingConditions(timeout: 2).eventually {
            assert executor.threadPoolExecutor.completedTaskCount == 2
            assert registry.get("ping.audit.events").tag("status", "failed").counter().count() == 2
        }

        cleanup:
        executor?.shutdown()
    }

    def "drops immediately when the bounded audit executor rejects work"() {
        given:
        def registry = new SimpleMeterRegistry()
        ThreadPoolTaskExecutor executor = Stub() {
            execute(_) >> { throw new RejectedExecutionException("full") }
        }
        def publisher = new KafkaAttemptAuditPublisher(Stub(KafkaTemplate), JsonMapper.shared(),
                properties(), executor, registry)

        expect:
        publisher.publish(event()) == AuditPublishStatus.DROPPED
        registry.get("ping.audit.events").tag("status", "dropped").counter().count() == 1
    }

    private static ThreadPoolTaskExecutor executor() {
        def executor = new ThreadPoolTaskExecutor()
        executor.corePoolSize = 1
        executor.maxPoolSize = 1
        executor.queueCapacity = 4
        executor.initialize()
        executor
    }

    private static AuditProperties properties() {
        new AuditProperties(true, "topic", 4)
    }

    private static AttemptAuditEvent event() {
        new AttemptAuditEvent(1, "event-1", "ping-1", Instant.ofEpochSecond(100),
                100, "PONG_RESPONDED", true, 200, "none")
    }
}
