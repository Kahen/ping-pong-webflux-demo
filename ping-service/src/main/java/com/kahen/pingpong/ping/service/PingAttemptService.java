package com.kahen.pingpong.ping.service;

import com.kahen.pingpong.ping.client.PongCallResult;
import com.kahen.pingpong.ping.client.PongClient;
import com.kahen.pingpong.ping.constant.PingClientConstants;
import com.kahen.pingpong.ping.constant.PingServiceConstants;
import com.kahen.pingpong.ping.ratelimit.PermitDecision;
import com.kahen.pingpong.ping.ratelimit.RateLimiter;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Scheduler;
import reactor.core.scheduler.Schedulers;

import java.time.Clock;
import java.util.Objects;

public class PingAttemptService {

    private final RateLimiter rateLimiter;
    private final PongClient pongClient;
    private final AttemptSink reporter;
    private final Clock clock;
    private final Scheduler fileScheduler;

    public PingAttemptService(RateLimiter rateLimiter, PongClient pongClient,
                              AttemptSink reporter, Clock clock) {
        this(rateLimiter, pongClient, reporter, clock, Schedulers.boundedElastic());
    }

    PingAttemptService(RateLimiter rateLimiter, PongClient pongClient,
                       AttemptSink reporter, Clock clock, Scheduler fileScheduler) {
        this.rateLimiter = Objects.requireNonNull(rateLimiter, PingServiceConstants.RATE_LIMITER_REQUIRED);
        this.pongClient = Objects.requireNonNull(pongClient, PingServiceConstants.PONG_CLIENT_REQUIRED);
        this.reporter = Objects.requireNonNull(reporter, PingServiceConstants.REPORTER_REQUIRED);
        this.clock = Objects.requireNonNull(clock, PingServiceConstants.CLOCK_REQUIRED);
        this.fileScheduler = Objects.requireNonNull(fileScheduler, PingServiceConstants.FILE_SCHEDULER_REQUIRED);
    }

    public Mono<AttemptResult> attempt() {
        return Mono.fromCallable(rateLimiter::tryAcquire)
                .subscribeOn(fileScheduler)
                .flatMap(decision -> callPongWhenAllowed(decision)
                        .onErrorResume(exception -> Mono.just(new AttemptResult(
                                AttemptOutcome.FAILED,
                                decision.windowSecond(),
                                decision.usedPermits(),
                                decision.permitLimit(),
                                null,
                                null,
                                errorDescription(exception)))))
                .onErrorResume(exception -> Mono.just(new AttemptResult(
                        AttemptOutcome.LOCAL_LIMITER_ERROR,
                        clock.instant().getEpochSecond(),
                        null,
                        null,
                        null,
                        null,
                        errorDescription(exception))))
                .publishOn(fileScheduler)
                .doOnNext(reporter::record);
    }

    private Mono<AttemptResult> callPongWhenAllowed(PermitDecision decision) {
        if (!decision.allowed()) {
            return Mono.just(new AttemptResult(AttemptOutcome.LOCAL_RATE_LIMITED,
                    decision.windowSecond(), decision.usedPermits(), decision.permitLimit(),
                    null, null, decision.reason()));
        }
        return pongClient.sayHello().map(result -> fromPong(decision, result));
    }

    private static AttemptResult fromPong(PermitDecision decision, PongCallResult result) {
        return new AttemptResult(result.outcome(), decision.windowSecond(),
                decision.usedPermits(), decision.permitLimit(),
                result.httpStatus(), result.response(), result.error());
    }

    private static String safeMessage(Throwable throwable) {
        return throwable.getMessage() == null ? PingClientConstants.NO_ERROR_MESSAGE : throwable.getMessage();
    }

    private static String errorDescription(Throwable throwable) {
        return throwable.getClass().getSimpleName()
                + PingClientConstants.ERROR_COMPONENT_SEPARATOR + safeMessage(throwable);
    }
}
