package com.kahen.pingpong.ping.client

import com.kahen.pingpong.ping.service.AttemptOutcome
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.web.reactive.function.client.ClientResponse
import org.springframework.web.reactive.function.client.ExchangeFunction
import org.springframework.web.reactive.function.client.WebClient
import reactor.core.publisher.Mono
import spock.lang.Specification

import java.time.Duration

class WebClientPongClientSpec extends Specification {

    def "classifies HTTP responses"() {
        given:
        def response = ClientResponse.create(HttpStatus.valueOf(status))
                .header("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                .body(body)
                .build()
        def client = clientReturning(Mono.just(response))

        when:
        def result = client.sayHello().block()

        then:
        result.outcome() == outcome
        result.httpStatus() == expectedStatus
        result.error() == error

        where:
        status | body                    || outcome                        | expectedStatus | error
        200    | '{"message":"World"}' || AttemptOutcome.PONG_RESPONDED  | 200            | null
        200    | '{"message":"Wrong"}' || AttemptOutcome.FAILED          | 200            | "invalid-pong-response"
        200    | '{"message":"NotWorld"}' || AttemptOutcome.FAILED       | 200            | "invalid-pong-response"
        429    | '{"detail":"limited"}'|| AttemptOutcome.PONG_THROTTLED  | 429            | null
        503    | "down"                  || AttemptOutcome.FAILED          | 503            | "unexpected-http-status"
    }

    def "treats an empty successful body as an invalid Pong response"() {
        given:
        def response = ClientResponse.create(HttpStatus.OK).build()

        expect:
        clientReturning(Mono.just(response)).sayHello().block().error() == "invalid-pong-response"
    }

    def "converts transport failures and timeouts into failed results"() {
        given:
        def client = new WebClientPongClient(
                WebClient.builder().exchangeFunction({ request -> responsePublisher } as ExchangeFunction).build(),
                timeout)

        when:
        def result = client.sayHello().block()

        then:
        result.outcome() == AttemptOutcome.FAILED
        result.error().contains(expected)

        where:
        responsePublisher                     | timeout                 || expected
        Mono.error(new IOException("network")) | Duration.ofSeconds(1)  || "IOException:network"
        Mono.error(new IOException())          | Duration.ofSeconds(1)  || "IOException:no-message"
        Mono.never()                           | Duration.ofMillis(10)  || "TimeoutException"
    }

    def "validates collaborators"() {
        when:
        new WebClientPongClient(webClient, timeout)

        then:
        thrown(NullPointerException)

        where:
        webClient           | timeout
        null                | Duration.ofSeconds(1)
        WebClient.create()  | null
    }

    def "Pong result factories preserve protocol details"() {
        expect:
        PongCallResult.responded("World").outcome() == AttemptOutcome.PONG_RESPONDED
        PongCallResult.throttled("limited").httpStatus() == 429
        PongCallResult.failed(null, null, "boom").error() == "boom"
    }

    private static WebClientPongClient clientReturning(Mono<ClientResponse> result) {
        ExchangeFunction exchange = { request -> result }
        new WebClientPongClient(WebClient.builder().exchangeFunction(exchange).build(), Duration.ofSeconds(1))
    }
}
