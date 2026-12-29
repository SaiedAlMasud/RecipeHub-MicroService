package com.recipehub.interaction.security;

import org.springframework.security.oauth2.jwt.JwtValidationException;

public final class TokenFailureClassifier {

    public enum Reason {
        TOKEN_EXPIRED,
        INVALID_TOKEN
    }

    private TokenFailureClassifier() {
    }

    public static Reason classify(Throwable failure) {
        Throwable current = failure;
        while (current != null) {
            if (current instanceof JwtValidationException validationException
                    && validationException.getErrors().stream()
                            .anyMatch(error -> error.getDescription() != null
                                    && error.getDescription().startsWith("Jwt expired at"))) {
                return Reason.TOKEN_EXPIRED;
            }
            current = current.getCause();
        }
        return Reason.INVALID_TOKEN;
    }
}
