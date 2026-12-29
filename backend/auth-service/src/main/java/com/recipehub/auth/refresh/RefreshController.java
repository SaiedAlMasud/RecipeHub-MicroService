package com.recipehub.auth.refresh;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import com.recipehub.auth.registration.AuthResponse;
import com.recipehub.auth.security.AuthRequestGuardFilter;
import com.recipehub.auth.token.RefreshCookieWriter;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class RefreshController {

    private final RefreshService refreshService;
    private final RefreshCookieWriter refreshCookieWriter;

    public RefreshController(
            RefreshService refreshService,
            RefreshCookieWriter refreshCookieWriter) {
        this.refreshService = refreshService;
        this.refreshCookieWriter = refreshCookieWriter;
    }

    @PostMapping(path = "/refresh", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<AuthResponse> refresh(
            HttpServletRequest request,
            HttpServletResponse response) {
        RefreshResult result = refreshService.refresh(readRefreshCookie(request));
        return switch (result.status()) {
            case SUCCESS -> {
                refreshCookieWriter.writeRefreshCookie(
                        response,
                        result.rawToken(),
                        result.maxAgeSeconds());
                yield ResponseEntity.ok()
                        .header(HttpHeaders.CACHE_CONTROL, "no-store")
                        .body(result.response());
            }
            case INVALID -> throw new InvalidRefreshTokenException();
            case REUSED -> throw new RefreshTokenReusedException();
            case CONFLICT -> throw new RefreshConflictException();
        };
    }

    private String readRefreshCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (AuthRequestGuardFilter.REFRESH_COOKIE.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }
}
