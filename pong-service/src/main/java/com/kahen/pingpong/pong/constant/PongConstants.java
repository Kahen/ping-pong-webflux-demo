package com.kahen.pingpong.pong.constant;

import com.kahen.pingpong.contract.constant.ProtocolMessages;

import java.net.URI;

public final class PongConstants {

    public static final int REQUESTS_PER_SECOND = 1;
    public static final String METRIC_REQUESTS = "pong.requests";
    public static final String METRIC_DESCRIPTION = "Pong request outcomes";
    public static final String METRIC_OUTCOME_TAG = "outcome";
    public static final String REQUEST_LOG_TEMPLATE =
            "window={} event=pong_request outcome={} http_status={} request={} response={}";
    public static final String INVALID_REQUEST = "invalid";
    public static final String EMPTY_VALUE = "none";
    public static final String RETRY_AFTER_SECONDS = "1";
    public static final URI INVALID_MESSAGE_PROBLEM_TYPE = URI.create("urn:problem:invalid-message");
    public static final URI THROTTLED_PROBLEM_TYPE = URI.create("urn:problem:pong-throttled");
    public static final String INVALID_MESSAGE_DETAIL =
            "message must be exactly '" + ProtocolMessages.HELLO + "'";
    public static final String THROTTLED_DETAIL = "Pong can handle only one request per second";
    public static final String LIMIT_POSITIVE = "limit must be positive";
    public static final String CLOCK_REQUIRED = "clock";

    private PongConstants() {
    }
}
