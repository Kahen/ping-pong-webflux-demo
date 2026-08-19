package com.kahen.pingpong.ping.service;

public record AttemptResult(
        AttemptOutcome outcome,
        long windowSecond,
        Integer usedPermits,
        Integer permitLimit,
        Integer httpStatus,
        String response,
        String error
) {
}
