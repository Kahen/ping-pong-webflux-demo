package com.kahen.pingpong.ping.ratelimit;

import com.kahen.pingpong.ping.constant.RateLimitConstants;

public record PermitDecision(boolean allowed, long windowSecond, int usedPermits,
                             int permitLimit, String reason) {

    static PermitDecision allowed(long windowSecond, int usedPermits, int permitLimit) {
        return new PermitDecision(true, windowSecond, usedPermits,
                permitLimit, RateLimitConstants.PERMIT_GRANTED_REASON);
    }

    static PermitDecision denied(long windowSecond, int usedPermits, int permitLimit) {
        return new PermitDecision(false, windowSecond, usedPermits,
                permitLimit, RateLimitConstants.LIMIT_EXHAUSTED_REASON);
    }
}
