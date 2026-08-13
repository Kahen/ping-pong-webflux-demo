package com.kahen.pingpong.pong.api;

import com.kahen.pingpong.contract.constant.ApiPaths;
import com.kahen.pingpong.contract.constant.ProtocolMessages;
import com.kahen.pingpong.contract.model.PingRequest;
import com.kahen.pingpong.contract.model.PongResponse;
import com.kahen.pingpong.pong.constant.PongConstants;
import com.kahen.pingpong.pong.core.FixedWindowThrottler;
import com.kahen.pingpong.pong.metrics.PongMetrics;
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

@RestController
@RequestMapping(ApiPaths.PONG)
public class PongController {

    private final FixedWindowThrottler throttler;
    private final PongMetrics metrics;

    public PongController(FixedWindowThrottler throttler, PongMetrics metrics) {
        this.throttler = throttler;
        this.metrics = metrics;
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
        if (!throttler.tryAcquire()) {
            metrics.increment(PongMetrics.Outcome.THROTTLED);
            ProblemDetail problem = problem(HttpStatus.TOO_MANY_REQUESTS,
                    PongConstants.THROTTLED_PROBLEM_TYPE, PongConstants.THROTTLED_DETAIL);
            return Mono.just(ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .header(HttpHeaders.RETRY_AFTER, PongConstants.RETRY_AFTER_SECONDS)
                    .body(problem));
        }

        metrics.increment(PongMetrics.Outcome.RESPONDED);
        return Mono.just(ResponseEntity.ok(new PongResponse(ProtocolMessages.WORLD)));
    }

    private ResponseEntity<?> badRequest() {
        metrics.increment(PongMetrics.Outcome.BAD_REQUEST);
        return ResponseEntity.badRequest().body(problem(HttpStatus.BAD_REQUEST,
                PongConstants.INVALID_MESSAGE_PROBLEM_TYPE, PongConstants.INVALID_MESSAGE_DETAIL));
    }

    private static ProblemDetail problem(HttpStatus status, URI type, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(type);
        problem.setTitle(status.getReasonPhrase());
        return problem;
    }
}
