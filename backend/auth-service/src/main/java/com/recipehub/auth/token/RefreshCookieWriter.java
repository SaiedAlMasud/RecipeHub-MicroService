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
        ResponseCookie cookie = ResponseCookie
                .from(AuthRequestGuardFilter.REFRESH_COOKIE, rawToken)
                .httpOnly(true)
                .secure(secure)
                .sameSite("Strict")
                .path(COOKIE_PATH)
                .maxAge(Duration.ofSeconds(maxAgeSeconds))
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
