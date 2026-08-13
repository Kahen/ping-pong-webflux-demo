package com.kahen.pingpong.ping.service;

public enum AttemptOutcome {
    PONG_RESPONDED,
    LOCAL_RATE_LIMITED,
    PONG_THROTTLED,
    FAILED,
    LOCAL_LIMITER_ERROR
}
