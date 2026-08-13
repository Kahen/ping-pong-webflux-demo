package com.kahen.pingpong.ping.service

import com.kahen.pingpong.ping.client.PongClient
import com.kahen.pingpong.ping.observability.AttemptReporter
import com.kahen.pingpong.ping.ratelimit.FileLockRateLimiter
import spock.lang.Specification

import java.time.Clock

class PingServiceConfigurationSpec extends Specification {

    def "wires the attempt service"() {
        expect:
        new PingServiceConfiguration().pingAttemptService(
                Stub(FileLockRateLimiter), Stub(PongClient), Stub(AttemptReporter), Clock.systemUTC()) != null
    }
}
