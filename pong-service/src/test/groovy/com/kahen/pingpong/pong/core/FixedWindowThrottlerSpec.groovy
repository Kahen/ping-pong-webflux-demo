package com.kahen.pingpong.pong.core

import spock.lang.Specification

import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class FixedWindowThrottlerSpec extends Specification {

    def "allows only the configured number of permits in an epoch second"() {
        given:
        def clock = new MutableClock(100)
        def throttler = new FixedWindowThrottler(clock, 2)

        expect:
        throttler.tryAcquire().allowed()
        throttler.tryAcquire().allowed()
        !throttler.tryAcquire().allowed()

        when:
        clock.setEpochSecond(101)

        then:
        throttler.tryAcquire() == new ThrottleDecision(true, 101)
    }

    def "fails closed when the clock moves backwards"() {
        given:
        def clock = new MutableClock(100)
        def throttler = new FixedWindowThrottler(clock, 1)
        throttler.tryAcquire()

        when:
        clock.setEpochSecond(99)

        then:
        !throttler.tryAcquire().allowed()
    }

    def "grants exactly one permit under concurrent contention"() {
        given:
        def throttler = new FixedWindowThrottler(new MutableClock(100), 1)
        def pool = Executors.newFixedThreadPool(16)
        def ready = new CountDownLatch(16)
        def start = new CountDownLatch(1)

        when:
        def futures = (1..16).collect {
            pool.submit {
                ready.countDown()
                start.await()
                throttler.tryAcquire().allowed()
            }
        }
        assert ready.await(5, TimeUnit.SECONDS)
        start.countDown()
        def granted = futures.count { it.get(5, TimeUnit.SECONDS) }
        pool.shutdownNow()

        then:
        granted == 1
    }

    def "rejects invalid construction"() {
        when:
        new FixedWindowThrottler(clock, limit)

        then:
        thrown(expected)

        where:
        clock               | limit || expected
        null                | 1     || NullPointerException
        new MutableClock(1) | 0     || IllegalArgumentException
    }
}
