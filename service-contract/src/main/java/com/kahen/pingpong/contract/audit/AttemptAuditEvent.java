package com.kahen.pingpong.contract.audit;

import java.time.Instant;

public record AttemptAuditEvent(
        int schemaVersion,
        String eventId,
        String instanceId,
        Instant occurredAt,
        long windowSecond,
        String outcome,
        boolean outboundAttempted,
        Integer httpStatus,
        String errorCode
) {
}
