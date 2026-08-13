package com.kahen.pingpong.ping.client;

import reactor.core.publisher.Mono;

public interface PongClient {

    Mono<PongCallResult> sayHello();
}
