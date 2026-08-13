package com.kahen.pingpong.ping.client;

import com.kahen.pingpong.ping.service.AttemptOutcome;
import org.springframework.http.HttpStatus;

public record PongCallResult(AttemptOutcome outcome, Integer httpStatus, String response, String error) {

    public static PongCallResult responded(String response) {
        return new PongCallResult(AttemptOutcome.PONG_RESPONDED, HttpStatus.OK.value(), response, null);
    }

    public static PongCallResult throttled(String response) {
        return new PongCallResult(AttemptOutcome.PONG_THROTTLED,
                HttpStatus.TOO_MANY_REQUESTS.value(), response, null);
    }

    public static PongCallResult failed(Integer status, String response, String error) {
        return new PongCallResult(AttemptOutcome.FAILED, status, response, error);
    }
}
