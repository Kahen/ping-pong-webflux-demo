package com.kahen.pingpong.ping.config;

import com.kahen.pingpong.ping.client.PongClient;
import com.kahen.pingpong.ping.client.WebClientPongClient;
import com.kahen.pingpong.ping.ratelimit.FileLockRateLimiter;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({PingProperties.class, RateLimitProperties.class, AuditProperties.class})
public class PingConfiguration {

    @Bean
    Clock pingClock() {
        return Clock.systemUTC();
    }

    @Bean
    FileLockRateLimiter fileLockRateLimiter(RateLimitProperties properties, Clock pingClock) {
        return new FileLockRateLimiter(properties.stateFile(), properties.permitsPerSecond(), pingClock);
    }

    @Bean
    PongClient pongClient(PingProperties properties) {
        WebClient webClient = WebClient.builder().baseUrl(properties.pongBaseUrl().toString()).build();
        return new WebClientPongClient(webClient, properties.requestTimeout());
    }
}
