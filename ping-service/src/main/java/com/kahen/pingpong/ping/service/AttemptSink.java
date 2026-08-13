package com.kahen.pingpong.ping.service;

public interface AttemptSink {

    void record(AttemptResult result);
}
