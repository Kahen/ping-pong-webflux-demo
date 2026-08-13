package com.kahen.pingpong.ping.ratelimit;

public interface RateLimiter {

    PermitDecision tryAcquire();
}
