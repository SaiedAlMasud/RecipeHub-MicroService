package com.recipehub.auth.jwt;

public class JwtValidationException extends RuntimeException {

    public enum Reason {
        TOKEN_EXPIRED,
        INVALID_TOKEN
    }

    private final Reason reason;

    public JwtValidationException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason getReason() {
        return reason;
    }
}
