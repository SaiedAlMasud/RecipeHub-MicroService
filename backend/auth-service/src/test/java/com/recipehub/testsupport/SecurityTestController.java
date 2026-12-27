package com.recipehub.testsupport;

import java.io.IOException;
import java.security.Principal;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import com.recipehub.auth.security.SecurityTestService;

import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class SecurityTestController {

    private final SecurityTestService securityTestService;
    private final AtomicInteger refreshCount = new AtomicInteger();
    private final AtomicInteger logoutCount = new AtomicInteger();
    private final AtomicInteger mutateCount = new AtomicInteger();
    private final AtomicInteger loginCount = new AtomicInteger();
    private final AtomicInteger registerCount = new AtomicInteger();

    public SecurityTestController(SecurityTestService securityTestService) {
        this.securityTestService = securityTestService;
    }

    @GetMapping("/test/security/protected")
    Map<String, Object> protectedEndpoint(Principal principal) {
        return Map.of("subject", principal.getName());
    }

    @GetMapping("/test/security/admin")
    @PreAuthorize("hasRole('ADMIN')")
    Map<String, Object> adminEndpoint() {
        return Map.of("ok", true);
    }

    @GetMapping("/test/security/service-admin")
    Map<String, Object> serviceAdminEndpoint() {
        return Map.of("result", securityTestService.adminOnly());
    }

    @PostMapping("/test/security/mutate")
    Map<String, Object> mutate() {
        return Map.of("count", mutateCount.incrementAndGet());
    }

    @GetMapping("/test/security/denied")
    void deniedInsideController() {
        throw new AccessDeniedException("denied inside controller");
    }

    @GetMapping("/test/security/authentication-failure")
    void authenticationFailureInsideController() {
        throw new InsufficientAuthenticationException("authentication failed inside controller");
    }

    @PostMapping("/test/security/error-dispatch")
    void errorDispatch(HttpServletResponse response) throws IOException {
        response.sendError(HttpServletResponse.SC_FORBIDDEN);
    }

    @PostMapping("/api/v1/auth/refresh")
    ResponseEntity<Void> refresh(HttpServletResponse response) {
        refreshCount.incrementAndGet();
        response.setHeader(HttpHeaders.SET_COOKIE, "recipehub_refresh=rotated; Path=/api/v1/auth");
        return ResponseEntity.ok().build();
    }

    @PostMapping("/api/v1/auth/logout")
    ResponseEntity<Void> logout(HttpServletResponse response) {
        logoutCount.incrementAndGet();
        response.setHeader(HttpHeaders.SET_COOKIE, "recipehub_refresh=; Max-Age=0; Path=/api/v1/auth");
        return ResponseEntity.ok().build();
    }

    @PostMapping("/api/v1/auth/register")
    Map<String, Object> register() {
        return Map.of("count", registerCount.incrementAndGet());
    }

    @PostMapping("/api/v1/auth/login")
    Map<String, Object> login() {
        return Map.of("count", loginCount.incrementAndGet());
    }

    public int refreshCount() {
        return refreshCount.get();
    }

    public int logoutCount() {
        return logoutCount.get();
    }

    public int mutateCount() {
        return mutateCount.get();
    }

    public int registerCount() {
        return registerCount.get();
    }

    public int loginCount() {
        return loginCount.get();
    }
}
