package com.kahen.pingpong.ping.config

import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer
import org.springframework.context.annotation.AnnotationConfigApplicationContext
import spock.lang.Specification

import java.nio.file.Path
import java.time.Duration

class PingConfigurationSpec extends Specification {

    def properties = new PingProperties("ping", URI.create("http://localhost:9999"),
            Duration.ofSeconds(1), Duration.ofMillis(100), Duration.ofMillis(50))
    def rateLimitProperties = new RateLimitProperties(Path.of("target/config-test-state"), 2)

    def "creates the clock limiter and Pong client"() {
        given:
        def configuration = new PingConfiguration()

        when:
        def clock = configuration.pingClock()
        def limiter = configuration.fileLockRateLimiter(rateLimitProperties, clock)
        def client = configuration.pongClient(properties)

        then:
        clock.zone.id == "Z"
        limiter != null
        client != null
    }

    def "binds rate-limit defaults from application yaml"() {
        given:
        def context = new AnnotationConfigApplicationContext()
        new ConfigDataApplicationContextInitializer().initialize(context)
        context.register(PingConfiguration)

        when:
        context.refresh()
        def bound = context.getBean(RateLimitProperties)

        then:
        bound.stateFile() == Path.of("runtime/rate-limit.state")
        bound.permitsPerSecond() == 2

        cleanup:
        context.close()
    }
}
