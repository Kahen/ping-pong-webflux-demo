package com.kahen.pingpong.pong.core;

import com.kahen.pingpong.pong.constant.PongConstants;

import java.time.Clock;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

public final class FixedWindowThrottler {

    private final Clock clock;
    private final int limit;
    private final AtomicReference<WindowState> state =
            new AtomicReference<>(new WindowState(Long.MIN_VALUE, 0));

    public FixedWindowThrottler(Clock clock, int limit) {
        this.clock = Objects.requireNonNull(clock, PongConstants.CLOCK_REQUIRED);
        if (limit < 1) {
            throw new IllegalArgumentException(PongConstants.LIMIT_POSITIVE);
        }
        this.limit = limit;
    }

    public ThrottleDecision tryAcquire() {
        long now = clock.instant().getEpochSecond();
        WindowState previous = state.getAndUpdate(current -> nextState(now, current));
        return new ThrottleDecision(!isDenied(now, previous), now);
    }

    private WindowState nextState(long now, WindowState current) {
        if (isDenied(now, current)) {
            return current;
        }
        return now == current.epochSecond()
                ? new WindowState(now, current.usedPermits() + 1)
                : new WindowState(now, 1);
    }

    private boolean isDenied(long now, WindowState current) {
        return now < current.epochSecond()
                || (now == current.epochSecond() && current.usedPermits() >= limit);
    }

    record WindowState(long epochSecond, int usedPermits) {
    }
}
