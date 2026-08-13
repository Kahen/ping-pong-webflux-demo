package com.kahen.pingpong.ping.service;

import com.kahen.pingpong.ping.client.PongClient;
import com.kahen.pingpong.ping.observability.AttemptReporter;
import com.kahen.pingpong.ping.ratelimit.FileLockRateLimiter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
public class PingServiceConfiguration {

    @Bean
    PingAttemptService pingAttemptService(FileLockRateLimiter rateLimiter, PongClient pongClient,
                                          AttemptReporter reporter, Clock pingClock) {
        return new PingAttemptService(rateLimiter, pongClient, reporter, pingClock);
    }
}
