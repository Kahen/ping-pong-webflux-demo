package com.kahen.pingpong.ping.observability;

import com.kahen.pingpong.contract.audit.AttemptAuditEvent;
import com.kahen.pingpong.contract.constant.AuditContractConstants;
import com.kahen.pingpong.ping.audit.AttemptAuditPublisher;
import com.kahen.pingpong.ping.audit.AuditPublishStatus;
import com.kahen.pingpong.ping.config.PingProperties;
import com.kahen.pingpong.ping.constant.AuditConstants;
import com.kahen.pingpong.ping.constant.PingObservabilityConstants;
import com.kahen.pingpong.ping.service.AttemptOutcome;
import com.kahen.pingpong.ping.service.AttemptResult;
import com.kahen.pingpong.ping.service.AttemptSink;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.time.Clock;
import java.util.UUID;
import java.util.function.Supplier;

@Component
public class AttemptReporter implements AttemptSink {

    private static final Logger LOGGER = LoggerFactory.getLogger(AttemptReporter.class);

    private final PingProperties properties;
    private final AttemptAuditPublisher auditPublisher;
    private final Clock clock;
    private final Supplier<String> eventIdSupplier;
    private final Map<AttemptOutcome, Counter> counters = new EnumMap<>(AttemptOutcome.class);

    @Autowired
    public AttemptReporter(PingProperties properties, MeterRegistry registry,
                           AttemptAuditPublisher auditPublisher, Clock clock) {
        this(properties, registry, auditPublisher, clock, () -> UUID.randomUUID().toString());
    }

    AttemptReporter(PingProperties properties, MeterRegistry registry,
                    AttemptAuditPublisher auditPublisher, Clock clock,
                    Supplier<String> eventIdSupplier) {
        this.properties = properties;
        this.auditPublisher = auditPublisher;
        this.clock = clock;
        this.eventIdSupplier = eventIdSupplier;
        for (AttemptOutcome outcome : AttemptOutcome.values()) {
            counters.put(outcome, Counter.builder(PingObservabilityConstants.ATTEMPTS_METRIC)
                    .description(PingObservabilityConstants.ATTEMPTS_DESCRIPTION)
                    .tag(PingObservabilityConstants.OUTCOME_TAG, outcome.name().toLowerCase(Locale.ROOT))
                    .register(registry));
        }
    }

    @Override
    public void record(AttemptResult result) {
        counters.get(result.outcome()).increment();
        String eventId = eventIdSupplier.get();
        LOGGER.info(PingObservabilityConstants.ATTEMPT_LOG_TEMPLATE,
                result.windowSecond(),
                clean(properties.instanceId()),
                result.outcome(),
                permitSummary(result),
                isOutbound(result.outcome()),
                result.httpStatus() == null ? PingObservabilityConstants.EMPTY_VALUE : result.httpStatus(),
                responseSummary(result),
                clean(result.error()),
                eventId);
        AttemptAuditEvent event = new AttemptAuditEvent(
                AuditContractConstants.SCHEMA_VERSION,
                eventId,
                properties.instanceId(),
                clock.instant(),
                result.windowSecond(),
                result.outcome().name(),
                isOutbound(result.outcome()),
                result.httpStatus(),
                clean(result.error()));
        AuditPublishStatus status;
        try {
            status = auditPublisher.publish(event);
        } catch (RuntimeException exception) {
            status = AuditPublishStatus.DROPPED;
        }
        LOGGER.debug(AuditConstants.AUDIT_ENQUEUE_LOG_TEMPLATE, eventId, status);
    }

    private static boolean isOutbound(AttemptOutcome outcome) {
        return outcome != AttemptOutcome.LOCAL_RATE_LIMITED
                && outcome != AttemptOutcome.LOCAL_LIMITER_ERROR;
    }

    private static String responseSummary(AttemptResult result) {
        return result.outcome() == AttemptOutcome.PONG_THROTTLED
                ? PingObservabilityConstants.EMPTY_VALUE
                : clean(result.response());
    }

    private static String permitSummary(AttemptResult result) {
        if (result.usedPermits() == null || result.permitLimit() == null) {
            return PingObservabilityConstants.EMPTY_VALUE;
        }
        return result.usedPermits() + PingObservabilityConstants.PERMIT_SEPARATOR + result.permitLimit();
    }

    private static String clean(String value) {
        if (value == null || value.isBlank()) {
            return PingObservabilityConstants.EMPTY_VALUE;
        }
        return PingObservabilityConstants.UNSAFE_LOG_CHARACTERS.matcher(value)
                .replaceAll(PingObservabilityConstants.LOG_FIELD_REPLACEMENT);
    }
}
