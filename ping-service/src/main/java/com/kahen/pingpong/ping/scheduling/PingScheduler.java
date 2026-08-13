package com.kahen.pingpong.ping.scheduling;

import com.kahen.pingpong.ping.config.PingProperties;
import com.kahen.pingpong.ping.constant.PingObservabilityConstants;
import com.kahen.pingpong.ping.service.PingAttemptService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;

import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;

@Component
public class PingScheduler implements SmartLifecycle {

    private static final Logger LOGGER = LoggerFactory.getLogger(PingScheduler.class);

    private final PingAttemptService attemptService;
    private final PingProperties properties;
    private final Clock clock;
    private final AtomicBoolean running = new AtomicBoolean();
    private volatile Disposable subscription;

    public PingScheduler(PingAttemptService attemptService, PingProperties properties, Clock clock) {
        this.attemptService = attemptService;
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    public synchronized void start() {
        if (!running.compareAndSet(false, true)) {
            return;
        }
        Duration initialDelay = delayUntilNextSecond(clock, properties.schedulerOffset());
        subscription = Flux.interval(initialDelay, properties.period())
                .onBackpressureDrop(tick -> LOGGER.warn(
                        PingObservabilityConstants.SCHEDULER_TICK_DROPPED_MESSAGE, tick))
                .concatMap(tick -> attemptService.attempt())
                .subscribe(
                        ignored -> { },
                        error -> {
                            running.set(false);
                            LOGGER.error(PingObservabilityConstants.SCHEDULER_TERMINATED_MESSAGE, error);
                        });
    }

    @Override
    public synchronized void stop() {
        if (!running.compareAndSet(true, false)) {
            return;
        }
        subscription.dispose();
        subscription = null;
    }

    @Override
    public boolean isRunning() {
        return running.get();
    }

    @Override
    public boolean isAutoStartup() {
        return true;
    }

    @Override
    public int getPhase() {
        return Integer.MAX_VALUE;
    }

    static Duration delayUntilNextSecond(Clock clock, Duration offset) {
        long millisWithinSecond = Math.floorMod(clock.millis(), 1_000L);
        return Duration.ofMillis(1_000L - millisWithinSecond).plus(offset);
    }
}
