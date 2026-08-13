package com.kahen.pingpong.ping.ratelimit;

public class LimiterException extends RuntimeException {

    public LimiterException(String message) {
        super(message);
    }

    public LimiterException(String message, Throwable cause) {
        super(message, cause);
    }
}
