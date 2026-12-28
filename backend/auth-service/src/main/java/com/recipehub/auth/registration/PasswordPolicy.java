package com.recipehub.auth.registration;

import java.nio.charset.StandardCharsets;

public final class PasswordPolicy {

    public static final int MIN_BYTES = 8;
    public static final int MAX_BYTES = 72;

    private PasswordPolicy() {
    }

    public static boolean isValid(String password) {
        if (password == null || password.isBlank()) {
            return false;
        }
        int byteLength = password.getBytes(StandardCharsets.UTF_8).length;
        return byteLength >= MIN_BYTES && byteLength <= MAX_BYTES;
    }
}
