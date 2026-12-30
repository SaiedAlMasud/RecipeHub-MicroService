package com.recipehub.auth.registration;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

import com.recipehub.auth.login.LoginRequest;
import com.recipehub.auth.login.LoginResult;
import com.recipehub.auth.login.LoginService;
import com.recipehub.auth.throttle.ClientIpResolver;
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
    private final LoginService loginService;
    private final ClientIpResolver clientIpResolver;
    private final RefreshCookieWriter refreshCookieWriter;

    public AuthController(
            RegistrationService registrationService,
            LoginService loginService,
            ClientIpResolver clientIpResolver,
            RefreshCookieWriter refreshCookieWriter) {
        this.registrationService = registrationService;
        this.loginService = loginService;
        this.clientIpResolver = clientIpResolver;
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

    @PostMapping(
            path = "/login",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<AuthResponse> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse response) {
        LoginResult result = loginService.login(
                request, clientIpResolver.resolve(httpRequest));
        refreshCookieWriter.writeRefreshCookie(
                response,
                result.refreshToken(),
                result.refreshCookieMaxAgeSeconds());
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(result.response());
    }
}
