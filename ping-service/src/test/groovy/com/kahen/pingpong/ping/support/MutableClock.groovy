package com.kahen.pingpong.ping.support

import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.concurrent.atomic.AtomicLong

class MutableClock extends Clock {
    private final AtomicLong millis

    MutableClock(long epochSecond) {
        this.millis = new AtomicLong(epochSecond * 1_000L)
    }

    void setEpochSecond(long epochSecond) {
        millis.set(epochSecond * 1_000L)
    }

    void setMillis(long value) {
        millis.set(value)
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
        Instant.ofEpochMilli(millis.get())
    }

    @Override
    long millis() {
        millis.get()
    }
}
