package com.kahen.pingpong.contract.constant;

public final class AuditContractConstants {

    public static final int SCHEMA_VERSION = 1;
    public static final String DEFAULT_TOPIC = "ping.attempt.audit.v1";
    public static final String DEAD_LETTER_SUFFIX = ".DLT";

    private AuditContractConstants() {
    }
}
