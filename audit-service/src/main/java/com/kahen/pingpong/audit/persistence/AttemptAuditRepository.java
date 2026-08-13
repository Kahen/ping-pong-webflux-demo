package com.kahen.pingpong.audit.persistence;

import com.kahen.pingpong.audit.constant.AuditServiceConstants;
import com.kahen.pingpong.contract.audit.AttemptAuditEvent;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;

@Repository
public class AttemptAuditRepository {

    private final JdbcTemplate jdbcTemplate;

    public AttemptAuditRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public boolean saveIfAbsent(AttemptAuditEvent event, String topic, int partition, long offset) {
        int updated = jdbcTemplate.update(AuditServiceConstants.PERSISTENCE_SQL,
                event.eventId(),
                event.schemaVersion(),
                event.instanceId(),
                Timestamp.from(event.occurredAt()),
                event.windowSecond(),
                event.outcome(),
                event.outboundAttempted(),
                event.httpStatus(),
                event.errorCode(),
                topic,
                partition,
                offset);
        return updated == 1;
    }
}
