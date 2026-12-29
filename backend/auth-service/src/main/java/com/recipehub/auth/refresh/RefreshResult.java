package com.recipehub.auth.refresh;

import com.recipehub.auth.registration.AuthResponse;

public record RefreshResult(
        Status status,
        AuthResponse response,
        String rawToken,
        long maxAgeSeconds) {

    public enum Status {
        SUCCESS,
        INVALID,
        REUSED,
        CONFLICT
    }

    public static RefreshResult success(
            AuthResponse response,
            String rawToken,
            long maxAgeSeconds) {
        return new RefreshResult(Status.SUCCESS, response, rawToken, maxAgeSeconds);
    }

    public static RefreshResult invalid() {
        return new RefreshResult(Status.INVALID, null, null, 0);
    }

    public static RefreshResult reused() {
        return new RefreshResult(Status.REUSED, null, null, 0);
    }

    public static RefreshResult conflict() {
        return new RefreshResult(Status.CONFLICT, null, null, 0);
    }

    @Override
    public String toString() {
        return "RefreshResult[status=" + status + "]";
    }
}
