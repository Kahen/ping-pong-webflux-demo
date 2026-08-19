package com.kahen.pingpong.pong.core;

public record ThrottleDecision(boolean allowed, long windowSecond) {
}
