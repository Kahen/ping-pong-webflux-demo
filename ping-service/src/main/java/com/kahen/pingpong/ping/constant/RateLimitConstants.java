package com.kahen.pingpong.ping.constant;

public final class RateLimitConstants {

    public static final String CONFIGURATION_PREFIX = "ping.rate-limit";
    public static final String CONFIGURATION_STATE_FILE_REQUIRED =
            "ping.rate-limit.state-file is required";
    public static final String CONFIGURATION_PERMITS_POSITIVE =
            "ping.rate-limit.permits-per-second must be positive";
    public static final String FORMAT_VERSION = "v1";
    public static final int MAXIMUM_STATE_BYTES = 128;
    public static final String FIELD_SEPARATOR = ",";
    public static final String FIELD_SEPARATOR_PATTERN = ",";
    public static final String RECORD_TERMINATOR = "\n";
    public static final int EXPECTED_FIELD_COUNT = 3;
    public static final String PERMIT_GRANTED_REASON = "permit-granted";
    public static final String LIMIT_EXHAUSTED_REASON = "limit-exhausted";
    public static final String STATE_FILE_REQUIRED = "stateFile";
    public static final String CLOCK_REQUIRED = "clock";
    public static final String LIMIT_POSITIVE = "limit must be positive";
    public static final String STATE_IO_FAILED = "rate-limit state I/O failed";
    public static final String EMPTY_EXISTING_STATE = "existing rate-limit state is empty";
    public static final String OVERLAPPING_LOCK = "overlapping rate-limit file lock";
    public static final String CLOCK_ROLLBACK =
            "clock moved backwards behind persisted rate-limit window";
    public static final String STATE_TOO_LARGE = "rate-limit state is too large";
    public static final String UNSUPPORTED_FORMAT = "rate-limit state has an unsupported format";
    public static final String INVALID_PERMIT_COUNT = "rate-limit state has an invalid permit count";
    public static final String NON_NUMERIC_VALUES = "rate-limit state contains non-numeric values";

    private RateLimitConstants() {
    }
}
