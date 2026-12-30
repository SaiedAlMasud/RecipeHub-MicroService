package com.recipehub.auth.throttle;

public record LoginThrottleKeys(
        String emailIpHash,
        String emailHash,
        String ipHash) {

    @Override
    public String toString() {
        return "LoginThrottleKeys[redacted]";
    }
}
