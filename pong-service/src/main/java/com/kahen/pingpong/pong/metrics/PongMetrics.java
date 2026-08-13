package com.kahen.pingpong.pong.metrics;

import com.kahen.pingpong.pong.constant.PongConstants;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.Map;

@Component
public class PongMetrics {

    public enum Outcome {
        RESPONDED,
        THROTTLED,
        BAD_REQUEST
    }

    private final Map<Outcome, Counter> counters;

    public PongMetrics(MeterRegistry registry) {
        counters = new EnumMap<>(Outcome.class);
        for (Outcome outcome : Outcome.values()) {
            counters.put(outcome, Counter.builder(PongConstants.METRIC_REQUESTS)
                    .description(PongConstants.METRIC_DESCRIPTION)
                    .tag(PongConstants.METRIC_OUTCOME_TAG, outcome.name().toLowerCase())
                    .register(registry));
        }
    }

    public void increment(Outcome outcome) {
        counters.get(outcome).increment();
    }
}
