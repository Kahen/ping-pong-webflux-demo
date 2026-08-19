package com.kahen.pingpong.pong.api;

import com.kahen.pingpong.contract.constant.ApiPaths;
import com.kahen.pingpong.contract.constant.ProtocolMessages;
import com.kahen.pingpong.contract.model.PingRequest;
import com.kahen.pingpong.contract.model.PongResponse;
import com.kahen.pingpong.pong.constant.PongConstants;
import com.kahen.pingpong.pong.core.FixedWindowThrottler;
import com.kahen.pingpong.pong.core.ThrottleDecision;
import com.kahen.pingpong.pong.metrics.PongMetrics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.time.Clock;

@RestController
@RequestMapping(ApiPaths.PONG)
public class PongController {

    private static final Logger LOGGER = LoggerFactory.getLogger(PongController.class);

    private final FixedWindowThrottler throttler;
    private final PongMetrics metrics;
    private final Clock clock;

    public PongController(FixedWindowThrottler throttler, PongMetrics metrics, Clock clock) {
        this.throttler = throttler;
        this.metrics = metrics;
        this.clock = clock;
    }

    @PostMapping
    public Mono<ResponseEntity<?>> pong(@RequestBody Mono<PingRequest> request) {
        return request
                .onErrorComplete()
                .flatMap(this::respond)
                .switchIfEmpty(Mono.fromSupplier(this::badRequest));
    }

    private Mono<ResponseEntity<?>> respond(PingRequest request) {
        if (!ProtocolMessages.HELLO.equals(request.message())) {
            return Mono.just(badRequest());
        }
        ThrottleDecision decision = throttler.tryAcquire();
        if (!decision.allowed()) {
            metrics.increment(PongMetrics.Outcome.THROTTLED);
            logRequest(decision.windowSecond(), PongMetrics.Outcome.THROTTLED,
                    HttpStatus.TOO_MANY_REQUESTS, ProtocolMessages.HELLO, PongConstants.EMPTY_VALUE);
            ProblemDetail problem = problem(HttpStatus.TOO_MANY_REQUESTS,
                    PongConstants.THROTTLED_PROBLEM_TYPE, PongConstants.THROTTLED_DETAIL);
            return Mono.just(ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .header(HttpHeaders.RETRY_AFTER, PongConstants.RETRY_AFTER_SECONDS)
                    .body(problem));
        }

        metrics.increment(PongMetrics.Outcome.RESPONDED);
        logRequest(decision.windowSecond(), PongMetrics.Outcome.RESPONDED,
                HttpStatus.OK, ProtocolMessages.HELLO, ProtocolMessages.WORLD);
        return Mono.just(ResponseEntity.ok(new PongResponse(ProtocolMessages.WORLD)));
    }

    private ResponseEntity<?> badRequest() {
        metrics.increment(PongMetrics.Outcome.BAD_REQUEST);
        logRequest(clock.instant().getEpochSecond(), PongMetrics.Outcome.BAD_REQUEST,
                HttpStatus.BAD_REQUEST, PongConstants.INVALID_REQUEST, PongConstants.EMPTY_VALUE);
        return ResponseEntity.badRequest().body(problem(HttpStatus.BAD_REQUEST,
                PongConstants.INVALID_MESSAGE_PROBLEM_TYPE, PongConstants.INVALID_MESSAGE_DETAIL));
    }

    private static void logRequest(long windowSecond, PongMetrics.Outcome outcome,
                                   HttpStatus status, String request, String response) {
        LOGGER.info(PongConstants.REQUEST_LOG_TEMPLATE,
                windowSecond, outcome, status.value(), request, response);
    }

    private static ProblemDetail problem(HttpStatus status, URI type, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(type);
        problem.setTitle(status.getReasonPhrase());
        return problem;
    }
}
