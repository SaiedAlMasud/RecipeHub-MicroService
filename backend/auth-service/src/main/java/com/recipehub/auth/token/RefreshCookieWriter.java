package com.recipehub.auth.token;

import java.time.Duration;

import jakarta.servlet.http.HttpServletResponse;

import com.recipehub.auth.security.AuthRequestGuardFilter;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

@Component
public class RefreshCookieWriter {

    public static final String COOKIE_PATH = "/api/v1/auth";

    private final boolean secure;

    public RefreshCookieWriter(AuthRefreshProperties properties) {
        this.secure = properties.isCookieSecure();
    }

    public void writeRefreshCookie(
            HttpServletResponse response,
            String rawToken,
            long maxAgeSeconds) {
        response.addHeader(HttpHeaders.SET_COOKIE, refreshCookieHeader(rawToken, maxAgeSeconds));
    }

    public void clearRefreshCookie(HttpServletResponse response) {
        response.addHeader(HttpHeaders.SET_COOKIE, clearCookieHeader());
    }

    public String clearCookieHeader() {
        return refreshCookieHeader("", 0);
    }

    private String refreshCookieHeader(String value, long maxAgeSeconds) {
        return ResponseCookie
                .from(AuthRequestGuardFilter.REFRESH_COOKIE, value)
                .httpOnly(true)
                .secure(secure)
                .sameSite("Strict")
                .path(COOKIE_PATH)
                .maxAge(Duration.ofSeconds(maxAgeSeconds))
                .build()
                .toString();
    }
}
