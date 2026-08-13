package com.kahen.pingpong.ping.audit;

import com.kahen.pingpong.contract.audit.AttemptAuditEvent;

public final class DisabledAttemptAuditPublisher implements AttemptAuditPublisher {

    @Override
    public AuditPublishStatus publish(AttemptAuditEvent event) {
        return AuditPublishStatus.DISABLED;
    }
}
