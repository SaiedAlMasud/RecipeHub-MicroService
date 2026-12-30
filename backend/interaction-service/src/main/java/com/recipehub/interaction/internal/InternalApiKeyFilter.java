package com.recipehub.interaction.internal;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import com.recipehub.interaction.exception.ApiErrorDetail;
import com.recipehub.interaction.exception.ApiErrorWriter;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class InternalApiKeyFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Internal-Api-Key";

    private final byte[] expectedKey;
    private final ApiErrorWriter errorWriter;

    public InternalApiKeyFilter(
            @Value("${internal.api-key:}") String configuredKey,
            ApiErrorWriter errorWriter) {
        this.expectedKey = configuredKey == null
                ? new byte[0]
                : configuredKey.getBytes(StandardCharsets.UTF_8);
        this.errorWriter = errorWriter;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return !(path.equals("/internal") || path.startsWith("/internal/"));
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        List<String> values = Collections.list(request.getHeaders(HEADER));
        boolean valid = expectedKey.length > 0
                && values.size() == 1
                && MessageDigest.isEqual(
                        expectedKey,
                        values.get(0).getBytes(StandardCharsets.UTF_8));
        if (!valid) {
            errorWriter.write(
                    request,
                    response,
                    401,
                    "INTERNAL_UNAUTHORIZED",
                    "Internal authentication required",
                    List.<ApiErrorDetail>of(),
                    Map.of());
            return;
        }
        filterChain.doFilter(request, response);
    }
}
