package com.kahen.pingpong.pong.api

import com.kahen.pingpong.contract.constant.ApiPaths
import com.kahen.pingpong.contract.constant.ProtocolMessages
import com.kahen.pingpong.contract.model.PingRequest
import com.kahen.pingpong.contract.model.PongResponse
import com.kahen.pingpong.pong.core.FixedWindowThrottler
import com.kahen.pingpong.pong.core.MutableClock
import com.kahen.pingpong.pong.metrics.PongMetrics
import ch.qos.logback.classic.Logger
import ch.qos.logback.core.read.ListAppender
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ProblemDetail
import org.springframework.test.web.reactive.server.WebTestClient
import reactor.core.publisher.Mono
import spock.lang.Specification

import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class PongControllerSpec extends Specification {

    def clock = new MutableClock(1_000)
    def registry = new SimpleMeterRegistry()
    def metrics = new PongMetrics(registry)
    def controller = new PongController(new FixedWindowThrottler(clock, 1), metrics, clock)
    def logger = LoggerFactory.getLogger(PongController) as Logger
    def appender = new ListAppender()

    def setup() {
        appender.start()
        logger.addAppender(appender)
    }

    def cleanup() {
        logger.detachAppender(appender)
        appender.stop()
    }

    def "returns World once and a standard 429 problem for additional requests"() {
        when:
        def first = controller.pong(Mono.just(new PingRequest(ProtocolMessages.HELLO))).block()
        def second = controller.pong(Mono.just(new PingRequest(ProtocolMessages.HELLO))).block()

        then:
        first.statusCode == HttpStatus.OK
        first.body == new PongResponse(ProtocolMessages.WORLD)
        second.statusCode == HttpStatus.TOO_MANY_REQUESTS
        second.headers.getFirst("Retry-After") == "1"
        second.body instanceof ProblemDetail
        second.body.type.toString() == "urn:problem:pong-throttled"
        registry.get("pong.requests").tag("outcome", "responded").counter().count() == 1
        registry.get("pong.requests").tag("outcome", "throttled").counter().count() == 1
        appender.list*.formattedMessage.contains(
                "window=1000 event=pong_request outcome=RESPONDED http_status=200 request=Hello response=World")
        appender.list*.formattedMessage.contains(
                "window=1000 event=pong_request outcome=THROTTLED http_status=429 request=Hello response=none")
    }

    def "rejects invalid and empty messages without consuming the window"() {
        when:
        def invalid = controller.pong(Mono.just(new PingRequest(message))).block()
        def valid = controller.pong(Mono.just(new PingRequest(ProtocolMessages.HELLO))).block()

        then:
        invalid.statusCode == HttpStatus.BAD_REQUEST
        invalid.body.type.toString() == "urn:problem:invalid-message"
        valid.statusCode == HttpStatus.OK

        where:
        message << ["hello", null]
    }

    def "rejects an empty request publisher"() {
        when:
        def response = controller.pong(Mono.empty()).block()

        then:
        response.statusCode == HttpStatus.BAD_REQUEST
        registry.get("pong.requests").tag("outcome", "bad_request").counter().count() == 1
        appender.list*.formattedMessage.contains(
                "window=1000 event=pong_request outcome=BAD_REQUEST http_status=400 request=invalid response=none")
    }

    def "maps request decoding failures to the standard bad-request response"() {
        when:
        def response = controller.pong(Mono.error(new IllegalArgumentException("malformed"))).block()

        then:
        response.statusCode == HttpStatus.BAD_REQUEST
        response.body instanceof ProblemDetail
        response.body.type.toString() == "urn:problem:invalid-message"
        registry.get("pong.requests").tag("outcome", "bad_request").counter().count() == 1
    }

    def "maps malformed JSON from the WebFlux HTTP contract to the standard problem"() {
        given:
        def client = WebTestClient.bindToController(controller).build()

        expect:
        client.post().uri(ApiPaths.PONG)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue('{')
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath('$.type').isEqualTo("urn:problem:invalid-message")
    }

    def "allows exactly one success through the concurrent WebFlux HTTP contract"() {
        given:
        def concurrentRegistry = new SimpleMeterRegistry()
        def concurrentClock = new MutableClock(2_000)
        def concurrentController = new PongController(
                new FixedWindowThrottler(concurrentClock, 1),
                new PongMetrics(concurrentRegistry), concurrentClock)
        def client = WebTestClient.bindToController(concurrentController).build()
        def pool = Executors.newFixedThreadPool(16)
        def ready = new CountDownLatch(16)
        def start = new CountDownLatch(1)

        when:
        def futures = (1..16).collect {
            pool.submit {
                ready.countDown()
                start.await()
                client.post().uri(ApiPaths.PONG)
                        .bodyValue([message: ProtocolMessages.HELLO])
                        .exchange()
                        .returnResult(Void).status.value()
            }
        }
        assert ready.await(5, TimeUnit.SECONDS)
        start.countDown()
        def statuses = futures.collect { it.get(5, TimeUnit.SECONDS) }

        then:
        statuses.count(HttpStatus.OK.value()) == 1
        statuses.count(HttpStatus.TOO_MANY_REQUESTS.value()) == 15
        concurrentRegistry.get("pong.requests").tag("outcome", "responded").counter().count() == 1
        concurrentRegistry.get("pong.requests").tag("outcome", "throttled").counter().count() == 15

        cleanup:
        pool?.shutdownNow()
    }

    def "exposes the reactive HTTP contract"() {
        given:
        def client = WebTestClient.bindToController(controller).build()

        expect:
        client.post().uri(ApiPaths.PONG)
                .bodyValue([message: ProtocolMessages.HELLO])
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath('$.message').isEqualTo(ProtocolMessages.WORLD)
    }
}
