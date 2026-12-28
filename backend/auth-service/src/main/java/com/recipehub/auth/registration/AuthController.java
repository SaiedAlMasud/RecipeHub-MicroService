package com.recipehub.auth.registration;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

import com.recipehub.auth.token.RefreshCookieWriter;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final RegistrationService registrationService;
    private final RefreshCookieWriter refreshCookieWriter;

    public AuthController(
            RegistrationService registrationService,
            RefreshCookieWriter refreshCookieWriter) {
        this.registrationService = registrationService;
        this.refreshCookieWriter = refreshCookieWriter;
    }

    @PostMapping(
            path = "/register",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<AuthResponse> register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletResponse response) {
        RegistrationResult result = registrationService.register(request);
        refreshCookieWriter.writeRefreshCookie(
                response,
                result.refreshToken(),
                result.refreshCookieMaxAgeSeconds());
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(result.response());
    }
}
