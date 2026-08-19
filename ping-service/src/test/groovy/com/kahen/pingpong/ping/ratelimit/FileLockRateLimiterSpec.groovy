package com.kahen.pingpong.ping.ratelimit

import com.kahen.pingpong.ping.support.MutableClock
import spock.lang.Specification
import spock.lang.TempDir

import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class FileLockRateLimiterSpec extends Specification {

    @TempDir
    Path tempDir

    def "shares two permits and resets on the next epoch second"() {
        given:
        def clock = new MutableClock(100)
        def state = tempDir.resolve("nested/rate-limit.state")
        def first = new FileLockRateLimiter(state, 2, clock)
        def second = new FileLockRateLimiter(state, 2, clock)

        expect:
        first.tryAcquire() == new PermitDecision(true, 100, 1, 2, "permit-granted")
        second.tryAcquire() == new PermitDecision(true, 100, 2, 2, "permit-granted")
        first.tryAcquire() == new PermitDecision(false, 100, 2, 2, "limit-exhausted")
        Files.readString(state) == "v1,100,2\n"

        when:
        clock.setEpochSecond(101)

        then:
        second.tryAcquire() == new PermitDecision(true, 101, 1, 2, "permit-granted")
    }

    def "fails closed when the clock moves behind persisted state"() {
        given:
        def clock = new MutableClock(100)
        def limiter = new FileLockRateLimiter(tempDir.resolve("state"), 2, clock)
        limiter.tryAcquire()

        when:
        clock.setEpochSecond(99)
        limiter.tryAcquire()

        then:
        def error = thrown(LimiterException)
        error.message.contains("clock moved backwards")
    }

    def "rejects malformed persisted state"() {
        given:
        def state = tempDir.resolve("state-${Math.abs(raw.hashCode())}")
        Files.writeString(state, raw)
        def limiter = new FileLockRateLimiter(state, 2, new MutableClock(100))

        when:
        limiter.tryAcquire()

        then:
        def error = thrown(LimiterException)
        error.message.contains(expected)

        where:
        raw             || expected
        "garbage"       || "unsupported format"
        "v2,100,1"      || "unsupported format"
        "v1,nope,1"     || "non-numeric"
        "v1,100,nope"   || "non-numeric"
        "v1,100,0"      || "invalid permit count"
        "v1,100,3"      || "invalid permit count"
    }

    def "rejects oversized persisted state"() {
        given:
        def state = tempDir.resolve("oversized")
        Files.writeString(state, "x" * 129)

        when:
        new FileLockRateLimiter(state, 2, new MutableClock(100)).tryAcquire()

        then:
        thrown(LimiterException)
    }

    def "fails closed for an existing empty state left by an interrupted writer"() {
        given:
        def state = tempDir.resolve("empty")
        Files.createFile(state)

        when:
        new FileLockRateLimiter(state, 2, new MutableClock(100)).tryAcquire()

        then:
        def error = thrown(LimiterException)
        error.message == "existing rate-limit state is empty"
    }

    def "fails closed when an aliased path overlaps a lock held in this JVM"() {
        given:
        def state = tempDir.resolve("locked")
        Files.writeString(state, "v1,100,1\n")
        def alias = tempDir.resolve("locked-alias")
        Files.createLink(alias, state)
        def channel = FileChannel.open(state, StandardOpenOption.READ, StandardOpenOption.WRITE)
        def lock = channel.lock()

        when:
        new FileLockRateLimiter(alias, 2, new MutableClock(100)).tryAcquire()

        then:
        def error = thrown(LimiterException)
        error.message == "overlapping rate-limit file lock"

        cleanup:
        lock?.release()
        channel?.close()
    }

    def "wraps file-system failures and still releases the process lock"() {
        given:
        def parentFile = tempDir.resolve("not-a-directory")
        Files.writeString(parentFile, "occupied")
        def limiter = new FileLockRateLimiter(parentFile.resolve("state"), 2, new MutableClock(100))

        when:
        limiter.tryAcquire()

        then:
        def error = thrown(LimiterException)
        error.message == "rate-limit state I/O failed"
        error.cause instanceof IOException

        when:
        limiter.tryAcquire()

        then:
        thrown(LimiterException)
    }

    def "grants exactly two permits across many limiter instances and threads"() {
        given:
        def state = tempDir.resolve("concurrent")
        def clock = new MutableClock(100)
        def limiters = (1..24).collect { new FileLockRateLimiter(state, 2, clock) }
        def pool = Executors.newFixedThreadPool(24)
        def ready = new CountDownLatch(24)
        def start = new CountDownLatch(1)

        when:
        def futures = limiters.collect { limiter ->
            pool.submit {
                ready.countDown()
                start.await()
                limiter.tryAcquire().allowed()
            }
        }
        assert ready.await(5, TimeUnit.SECONDS)
        start.countDown()
        def allowed = futures.count { it.get(5, TimeUnit.SECONDS) }
        pool.shutdownNow()

        then:
        allowed == 2
    }

    def "validates constructor inputs"() {
        when:
        new FileLockRateLimiter(path, limit, clock)

        then:
        thrown(expected)

        where:
        path                 | limit | clock                 || expected
        null                 | 1     | new MutableClock(1)   || NullPointerException
        Path.of("state")     | 1     | null                  || NullPointerException
        Path.of("state")     | 0     | new MutableClock(1)   || IllegalArgumentException
    }

    def "permit decision factories describe their decisions"() {
        expect:
        PermitDecision.allowed(10, 1, 2) == new PermitDecision(true, 10, 1, 2, "permit-granted")
        PermitDecision.denied(10, 2, 2) == new PermitDecision(false, 10, 2, 2, "limit-exhausted")
    }

    def "limiter exceptions retain messages and causes"() {
        given:
        def cause = new IOException("disk")

        expect:
        new LimiterException("plain").message == "plain"
        new LimiterException("wrapped", cause).cause.is(cause)
    }
}
