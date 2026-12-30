package com.recipehub.auth.security;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import com.recipehub.auth.exception.ApiErrorDetail;
import com.recipehub.auth.exception.ApiErrorWriter;
import com.recipehub.auth.exception.RequestIdResolver;

import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.UriUtils;

@Component
public class AuthRequestGuardFilter extends OncePerRequestFilter {

    public static final String CSRF_HEADER = "X-CSRF-Header";
    public static final String REFRESH_COOKIE = "recipehub_refresh";

    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS", "TRACE");
    private static final String REGISTER_PATH = "/api/v1/auth/register";
    private static final String LOGIN_PATH = "/api/v1/auth/login";
    private static final String REFRESH_PATH = "/api/v1/auth/refresh";
    private static final String LOGOUT_PATH = "/api/v1/auth/logout";

    private final Set<String> allowedOrigins;
    private final ApiErrorWriter errorWriter;

    public AuthRequestGuardFilter(
            AuthSecurityProperties properties,
            ApiErrorWriter errorWriter) {
        this.allowedOrigins = validateAllowedOrigins(properties.getAllowedOrigins());
        this.errorWriter = errorWriter;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        response.setHeader(RequestIdResolver.HEADER, RequestIdResolver.resolve(request));
        String method = request.getMethod();
        String path = normalizePath(request);
        if (path.equals("/internal") || path.startsWith("/internal/")) {
            filterChain.doFilter(request, response);
            return;
        }
        if (SAFE_METHODS.contains(method)) {
            filterChain.doFilter(request, response);
            return;
        }
        if (!hasAllowedOrigin(request)) {
            reject(request, response, 403, "CSRF_ORIGIN_INVALID",
                    "Invalid or missing Origin");
            return;
        }
        if (isPost(method) && (REGISTER_PATH.equals(path) || LOGIN_PATH.equals(path))
                && !isJsonContentType(request)) {
            reject(request, response, 415, "UNSUPPORTED_MEDIA_TYPE",
                    "Unsupported media type");
            return;
        }
        if (requiresCsrf(request, method, path) && !hasValidCsrfHeader(request)) {
            reject(request, response, 403, "CSRF_HEADER_MISSING",
                    "Missing or invalid CSRF header");
            return;
        }
        filterChain.doFilter(request, response);
    }

    private boolean requiresCsrf(HttpServletRequest request, String method, String path) {
        if (isPost(method) && (REFRESH_PATH.equals(path) || LOGOUT_PATH.equals(path))) {
            return true;
        }
        if (REGISTER_PATH.equals(path) || LOGIN_PATH.equals(path)) {
            return false;
        }
        return hasRefreshCookie(request);
    }

    private boolean hasAllowedOrigin(HttpServletRequest request) {
        List<String> origins = Collections.list(request.getHeaders("Origin"));
        return origins.size() == 1 && allowedOrigins.contains(origins.get(0));
    }

    private boolean hasValidCsrfHeader(HttpServletRequest request) {
        List<String> values = Collections.list(request.getHeaders(CSRF_HEADER));
        return values.size() == 1 && "1".equals(values.get(0));
    }

    private boolean isJsonContentType(HttpServletRequest request) {
        String contentType = request.getContentType();
        if (contentType == null || contentType.isBlank()) {
            return false;
        }
        try {
            return MediaType.APPLICATION_JSON.equalsTypeAndSubtype(
                    MediaType.parseMediaType(contentType));
        } catch (InvalidMediaTypeException exception) {
            return false;
        }
    }

    private boolean hasRefreshCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return false;
        }
        for (Cookie cookie : cookies) {
            if (REFRESH_COOKIE.equals(cookie.getName())) {
                return true;
            }
        }
        return false;
    }

    private boolean isPost(String method) {
        return "POST".equals(method);
    }

    private void reject(
            HttpServletRequest request,
            HttpServletResponse response,
            int status,
            String code,
            String message) throws IOException {
        errorWriter.write(
                request,
                response,
                status,
                code,
                message,
                List.<ApiErrorDetail>of(),
                Map.of());
    }

    private String normalizePath(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath)) {
            uri = uri.substring(contextPath.length());
        }
        String decoded;
        try {
            decoded = UriUtils.decode(uri, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException exception) {
            return "";
        }
        List<String> segments = new ArrayList<>();
        for (String segment : decoded.replace('\\', '/').split("/")) {
            int parameterStart = segment.indexOf(';');
            if (parameterStart >= 0) {
                segment = segment.substring(0, parameterStart);
            }
            if (segment.isEmpty() || ".".equals(segment)) {
                continue;
            }
            if ("..".equals(segment)) {
                if (segments.isEmpty()) {
                    return "";
                }
                segments.remove(segments.size() - 1);
                continue;
            }
            segments.add(segment);
        }
        if (segments.isEmpty()) {
            return "/";
        }
        StringBuilder normalized = new StringBuilder();
        for (String segment : segments) {
            normalized.append('/').append(segment);
        }
        return normalized.toString();
    }

    private static Set<String> validateAllowedOrigins(List<String> configuredOrigins) {
        if (configuredOrigins == null || configuredOrigins.isEmpty()) {
            throw new IllegalStateException("At least one allowed Origin must be configured");
        }
        List<String> validated = new ArrayList<>();
        for (String origin : configuredOrigins) {
            if (origin == null || origin.isBlank() || !origin.equals(origin.trim())
                    || origin.contains("*")) {
                throw new IllegalStateException("Invalid allowed Origin configuration");
            }
            URI uri;
            try {
                uri = URI.create(origin);
            } catch (IllegalArgumentException exception) {
                throw new IllegalStateException("Invalid allowed Origin configuration");
            }
            String scheme = uri.getScheme();
            if (scheme == null
                    || (!"http".equals(scheme) && !"https".equals(scheme))
                    || uri.getHost() == null
                    || uri.getHost().isBlank()
                    || uri.getRawUserInfo() != null
                    || uri.getRawQuery() != null
                    || uri.getRawFragment() != null
                    || (uri.getRawPath() != null && !uri.getRawPath().isEmpty())
                    || !origin.equals(scheme + "://" + uri.getRawAuthority())) {
                throw new IllegalStateException("Invalid allowed Origin configuration");
            }
            validated.add(origin);
        }
        return Set.copyOf(validated);
    }
}
