package com.kahen.pingpong.ping.scheduling

import com.kahen.pingpong.ping.config.PingProperties
import com.kahen.pingpong.ping.service.AttemptOutcome
import com.kahen.pingpong.ping.service.AttemptResult
import com.kahen.pingpong.ping.service.PingAttemptService
import com.kahen.pingpong.ping.support.MutableClock
import reactor.core.publisher.Mono
import spock.lang.Specification
import spock.util.concurrent.PollingConditions

import java.time.Duration
import java.util.concurrent.atomic.AtomicInteger

class PingSchedulerSpec extends Specification {

    def "starts once, schedules attempts, and stops idempotently"() {
        given:
        def calls = new AtomicInteger()
        PingAttemptService service = Stub() {
            attempt() >> {
                calls.incrementAndGet()
                Mono.just(new AttemptResult(AttemptOutcome.LOCAL_RATE_LIMITED,
                        1, 2, 2, null, null, "limit"))
            }
        }
        def clock = new MutableClock(0)
        clock.setMillis(999)
        def scheduler = new PingScheduler(service, properties(Duration.ofMillis(15)), clock)

        expect:
        scheduler.autoStartup
        scheduler.phase == Integer.MAX_VALUE
        !scheduler.running

        when:
        scheduler.stop()
        scheduler.start()
        scheduler.start()

        then:
        new PollingConditions(timeout: 2).eventually {
            assert calls.get() >= 2
            assert scheduler.running
        }

        when:
        scheduler.stop()
        scheduler.stop()

        then:
        !scheduler.running
    }

    def "marks itself stopped if the reactive schedule terminates"() {
        given:
        PingAttemptService service = Stub() {
            attempt() >> Mono.error(new IllegalStateException("boom"))
        }
        def clock = new MutableClock(0)
        clock.setMillis(999)
        def scheduler = new PingScheduler(service, properties(Duration.ofMillis(10)), clock)

        when:
        scheduler.start()

        then:
        new PollingConditions(timeout: 2).eventually {
            assert !scheduler.running
        }
    }

    def "drops ticks instead of terminating or replaying a backlog while an attempt is slow"() {
        given:
        def calls = new AtomicInteger()
        PingAttemptService service = Stub() {
            attempt() >> {
                calls.incrementAndGet()
                Mono.delay(Duration.ofMillis(40))
                        .map { new AttemptResult(AttemptOutcome.FAILED,
                                1, 1, 2, null, null, "slow") }
            }
        }
        def clock = new MutableClock(0)
        clock.setMillis(999)
        def scheduler = new PingScheduler(service, properties(Duration.ofMillis(5)), clock)

        when:
        scheduler.start()
        Thread.sleep(140)

        then:
        scheduler.running
        calls.get() >= 2
        calls.get() <= 5

        cleanup:
        scheduler?.stop()
    }

    def "aligns the first tick to the next epoch second plus offset"() {
        given:
        def clock = new MutableClock(0)
        clock.setMillis(millis)

        expect:
        PingScheduler.delayUntilNextSecond(clock, Duration.ofMillis(100)) == Duration.ofMillis(expected)

        where:
        millis | expected
        0      | 1100
        250    | 850
        -1     | 101
    }

    private static PingProperties properties(Duration period) {
        new PingProperties("ping", URI.create("http://localhost:8081"),
                period, Duration.ZERO, Duration.ofMillis(100))
    }
}
