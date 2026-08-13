package com.kahen.pingpong.pong.config;

import com.kahen.pingpong.pong.core.FixedWindowThrottler;
import com.kahen.pingpong.pong.constant.PongConstants;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
public class PongConfiguration {

    @Bean
    Clock pongClock() {
        return Clock.systemUTC();
    }

    @Bean
    FixedWindowThrottler pongThrottler(Clock pongClock) {
        return new FixedWindowThrottler(pongClock, PongConstants.REQUESTS_PER_SECOND);
    }
}
