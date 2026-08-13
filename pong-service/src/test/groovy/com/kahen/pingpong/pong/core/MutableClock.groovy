package com.kahen.pingpong.pong.core

import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.concurrent.atomic.AtomicLong

final class MutableClock extends Clock {
    private final AtomicLong epochSecond

    MutableClock(long epochSecond) {
        this.epochSecond = new AtomicLong(epochSecond)
    }

    void setEpochSecond(long value) {
        epochSecond.set(value)
    }

    @Override
    ZoneId getZone() {
        ZoneOffset.UTC
    }

    @Override
    Clock withZone(ZoneId zone) {
        this
    }

    @Override
    Instant instant() {
        Instant.ofEpochSecond(epochSecond.get())
    }
}
