package com.kahen.pingpong.ping.ratelimit;

import com.kahen.pingpong.ping.constant.RateLimitConstants;

public record PermitDecision(boolean allowed, long windowSecond, int usedPermits, String reason) {

    static PermitDecision allowed(long windowSecond, int usedPermits) {
        return new PermitDecision(true, windowSecond, usedPermits, RateLimitConstants.PERMIT_GRANTED_REASON);
    }

    static PermitDecision denied(long windowSecond, int usedPermits) {
        return new PermitDecision(false, windowSecond, usedPermits, RateLimitConstants.LIMIT_EXHAUSTED_REASON);
    }
}
