package com.kahen.pingpong.ping.service

import com.kahen.pingpong.ping.client.PongCallResult
import com.kahen.pingpong.ping.client.PongClient
import com.kahen.pingpong.ping.ratelimit.PermitDecision
import com.kahen.pingpong.ping.ratelimit.RateLimiter
import reactor.core.publisher.Mono
import reactor.core.scheduler.Schedulers
import spock.lang.Specification

import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.atomic.AtomicReference

class PingAttemptServiceSpec extends Specification {

    def clock = Clock.fixed(Instant.ofEpochSecond(123), ZoneOffset.UTC)

    def "maps every Pong result and reports it"() {
        given:
        RateLimiter limiter = Stub() {
            tryAcquire() >> new PermitDecision(true, 123, 1, 2, "permit-granted")
        }
        PongClient client = Stub() {
            sayHello() >> Mono.just(pongResult)
        }
        AttemptSink sink = Mock()
        def service = new PingAttemptService(limiter, client, sink, clock, Schedulers.immediate())

        when:
        def result = service.attempt().block()

        then:
        result == expected
        1 * sink.record(expected)

        where:
        pongResult                                      || expected
        PongCallResult.responded("World")               || new AttemptResult(AttemptOutcome.PONG_RESPONDED, 123, 1, 2, 200, "World", null)
        PongCallResult.throttled("limited")             || new AttemptResult(AttemptOutcome.PONG_THROTTLED, 123, 1, 2, 429, "limited", null)
        PongCallResult.failed(503, "down", "upstream")  || new AttemptResult(AttemptOutcome.FAILED, 123, 1, 2, 503, "down", "upstream")
    }

    def "does not call Pong when the shared limit is exhausted"() {
        given:
        RateLimiter limiter = Stub() {
            tryAcquire() >> new PermitDecision(false, 123, 2, 2, "limit-exhausted")
        }
        PongClient client = Mock()
        def reported = []
        AttemptSink sink = { attempt -> reported << attempt }
        def service = new PingAttemptService(limiter, client, sink, clock, Schedulers.immediate())

        when:
        def result = service.attempt().block()

        then:
        result.outcome() == AttemptOutcome.LOCAL_RATE_LIMITED
        result.usedPermits() == 2
        result.permitLimit() == 2
        result.error() == "limit-exhausted"
        0 * client.sayHello()
        reported == [result]
    }

    def "fails closed and safely reports limiter errors"() {
        given:
        RateLimiter limiter = Stub() {
            tryAcquire() >> { throw error }
        }
        PongClient client = Mock()
        def reported = []
        AttemptSink sink = { attempt -> reported << attempt }
        def service = new PingAttemptService(limiter, client, sink, clock, Schedulers.immediate())

        when:
        def result = service.attempt().block()

        then:
        result.outcome() == AttemptOutcome.LOCAL_LIMITER_ERROR
        result.windowSecond() == 123
        result.error() == expected
        0 * client.sayHello()
        reported == [result]

        where:
        error                         || expected
        new RuntimeException("disk")  || "RuntimeException:disk"
        new RuntimeException()        || "RuntimeException:no-message"
    }

    def "classifies unexpected Pong client publisher errors as failed after a permit is granted"() {
        given:
        RateLimiter limiter = Stub() {
            tryAcquire() >> new PermitDecision(true, 123, 1, 2, "permit-granted")
        }
        PongClient client = Stub() {
            sayHello() >> Mono.error(new IOException("connection-reset"))
        }
        def reported = []
        AttemptSink sink = { attempt -> reported << attempt }
        def service = new PingAttemptService(limiter, client, sink, clock, Schedulers.immediate())

        when:
        def result = service.attempt().block()

        then:
        result == new AttemptResult(AttemptOutcome.FAILED, 123, 1, 2, null, null,
                "IOException:connection-reset")
        reported == [result]
    }

    def "public constructor runs file work on the bounded elastic scheduler"() {
        given:
        String limiterThread = null
        RateLimiter limiter = Stub() {
            tryAcquire() >> {
                limiterThread = Thread.currentThread().name
                new PermitDecision(false, 123, 2, 2, "limit-exhausted")
            }
        }
        AttemptSink sink = Stub()
        def service = new PingAttemptService(limiter, Stub(PongClient), sink, clock)

        when:
        service.attempt().block()

        then:
        limiterThread.contains("boundedElastic")
    }

    def "moves reporting off an asynchronous HTTP response thread"() {
        given:
        RateLimiter limiter = Stub() {
            tryAcquire() >> new PermitDecision(true, 123, 1, 2, "permit-granted")
        }
        def httpScheduler = Schedulers.newSingle("simulated-http-event-loop")
        PongClient client = Stub() {
            sayHello() >> Mono.fromCallable {
                PongCallResult.responded("World")
            }.subscribeOn(httpScheduler)
        }
        def reporterThread = new AtomicReference<String>()
        AttemptSink sink = { ignored -> reporterThread.set(Thread.currentThread().name) }
        def service = new PingAttemptService(limiter, client, sink, clock)

        when:
        service.attempt().block()

        then:
        reporterThread.get().contains("boundedElastic")
        !reporterThread.get().contains("simulated-http-event-loop")

        cleanup:
        httpScheduler?.dispose()
    }

    def "validates all collaborators"() {
        when:
        new PingAttemptService(limiter, client, sink, suppliedClock, Schedulers.immediate())

        then:
        thrown(NullPointerException)

        where:
        limiter            | client            | sink              | suppliedClock
        null               | Stub(PongClient)  | Stub(AttemptSink) | Clock.systemUTC()
        Stub(RateLimiter)  | null              | Stub(AttemptSink) | Clock.systemUTC()
        Stub(RateLimiter)  | Stub(PongClient)  | null              | Clock.systemUTC()
        Stub(RateLimiter)  | Stub(PongClient)  | Stub(AttemptSink) | null
    }
}
