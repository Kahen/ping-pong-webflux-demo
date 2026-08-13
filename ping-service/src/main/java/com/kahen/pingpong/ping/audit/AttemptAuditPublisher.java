package com.kahen.pingpong.ping.audit;

import com.kahen.pingpong.contract.audit.AttemptAuditEvent;

public interface AttemptAuditPublisher {

    AuditPublishStatus publish(AttemptAuditEvent event);
}
