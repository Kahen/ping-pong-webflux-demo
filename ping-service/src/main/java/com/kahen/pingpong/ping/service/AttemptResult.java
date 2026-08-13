package com.kahen.pingpong.ping.service;

public record AttemptResult(
        AttemptOutcome outcome,
        long windowSecond,
        Integer httpStatus,
        String response,
        String error
) {
}
