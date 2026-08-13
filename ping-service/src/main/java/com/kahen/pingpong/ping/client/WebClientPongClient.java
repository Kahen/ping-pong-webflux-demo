package com.kahen.pingpong.ping.client;

import com.kahen.pingpong.contract.constant.ApiPaths;
import com.kahen.pingpong.contract.constant.ProtocolMessages;
import com.kahen.pingpong.contract.model.PingRequest;
import com.kahen.pingpong.contract.model.PongResponse;
import com.kahen.pingpong.ping.constant.PingClientConstants;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.Objects;

public final class WebClientPongClient implements PongClient {

    private final WebClient webClient;
    private final Duration timeout;

    public WebClientPongClient(WebClient webClient, Duration timeout) {
        this.webClient = Objects.requireNonNull(webClient, PingClientConstants.WEB_CLIENT_REQUIRED);
        this.timeout = Objects.requireNonNull(timeout, PingClientConstants.TIMEOUT_REQUIRED);
    }

    @Override
    public Mono<PongCallResult> sayHello() {
        return webClient.post()
                .uri(ApiPaths.PONG)
                .bodyValue(new PingRequest(ProtocolMessages.HELLO))
                .exchangeToMono(this::classify)
                .timeout(timeout)
                .onErrorResume(exception -> Mono.just(PongCallResult.failed(
                        null, null, exception.getClass().getSimpleName()
                                + PingClientConstants.ERROR_COMPONENT_SEPARATOR + safeMessage(exception))));
    }

    private Mono<PongCallResult> classify(ClientResponse response) {
        int status = response.statusCode().value();
        if (status == HttpStatus.OK.value()) {
            return response.bodyToMono(PongResponse.class)
                    .map(pong -> ProtocolMessages.WORLD.equals(pong.message())
                            ? PongCallResult.responded(pong.message())
                            : PongCallResult.failed(status, pong.message(),
                                    PingClientConstants.INVALID_PONG_RESPONSE))
                    .defaultIfEmpty(PongCallResult.failed(
                            status, null, PingClientConstants.INVALID_PONG_RESPONSE));
        }
        return response.bodyToMono(String.class)
                .defaultIfEmpty(PingClientConstants.EMPTY_RESPONSE_BODY)
                .map(body -> {
                    if (status == HttpStatus.TOO_MANY_REQUESTS.value()) {
                        return PongCallResult.throttled(body);
                    }
                    return PongCallResult.failed(status, body, PingClientConstants.UNEXPECTED_HTTP_STATUS);
                });
    }

    private static String safeMessage(Throwable throwable) {
        return throwable.getMessage() == null ? PingClientConstants.NO_ERROR_MESSAGE : throwable.getMessage();
    }
}
