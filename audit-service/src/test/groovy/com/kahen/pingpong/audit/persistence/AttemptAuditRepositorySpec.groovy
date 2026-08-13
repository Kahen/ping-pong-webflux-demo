package com.kahen.pingpong.audit.persistence

import com.kahen.pingpong.contract.audit.AttemptAuditEvent
import org.springframework.jdbc.core.JdbcTemplate
import spock.lang.Specification

import java.time.Instant

class AttemptAuditRepositorySpec extends Specification {

    def "maps the complete event and Kafka coordinates and reports insert status"() {
        given:
        JdbcTemplate template = Mock()
        def repository = new AttemptAuditRepository(template)
        def event = new AttemptAuditEvent(1, "event-1", "ping-1", Instant.ofEpochSecond(100),
                100, "PONG_RESPONDED", true, 200, "none")

        when:
        def inserted = repository.saveIfAbsent(event, "topic", 2, 42)

        then:
        1 * template.update(_, "event-1", 1, "ping-1", { it.toInstant() == Instant.ofEpochSecond(100) },
                100L, "PONG_RESPONDED", true, 200, "none", "topic", 2, 42L) >> updated
        inserted == expected

        where:
        updated || expected
        1       || true
        0       || false
    }
}
