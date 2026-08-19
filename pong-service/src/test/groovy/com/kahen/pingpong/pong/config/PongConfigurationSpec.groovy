package com.kahen.pingpong.pong.config

import spock.lang.Specification

class PongConfigurationSpec extends Specification {

    def "creates a UTC clock and one-per-second throttler"() {
        given:
        def configuration = new PongConfiguration()

        when:
        def clock = configuration.pongClock()
        def throttler = configuration.pongThrottler(clock)

        then:
        clock.zone.id == "Z"
        throttler.tryAcquire().allowed()
        !throttler.tryAcquire().allowed()
    }
}
