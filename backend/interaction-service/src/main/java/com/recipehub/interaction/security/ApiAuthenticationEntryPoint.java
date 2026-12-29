package com.recipehub.interaction.security;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import com.recipehub.interaction.exception.ApiErrorDetail;
import com.recipehub.interaction.exception.ApiErrorWriter;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

@Component
public class ApiAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final ApiErrorWriter errorWriter;

    public ApiAuthenticationEntryPoint(ApiErrorWriter errorWriter) {
        this.errorWriter = errorWriter;
    }

    @Override
    public void commence(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException authenticationException) throws IOException {
        if (isTokenFailure(authenticationException)) {
            TokenFailureClassifier.Reason reason =
                    TokenFailureClassifier.classify(authenticationException);
            String error = reason == TokenFailureClassifier.Reason.TOKEN_EXPIRED
                    ? "TOKEN_EXPIRED"
                    : "INVALID_TOKEN";
            String message = reason == TokenFailureClassifier.Reason.TOKEN_EXPIRED
                    ? "Access token has expired"
                    : "Invalid access token";
            errorWriter.write(
                    request,
                    response,
                    HttpStatus.UNAUTHORIZED.value(),
                    error,
                    message,
                    List.<ApiErrorDetail>of(),
                    Map.of(HttpHeaders.WWW_AUTHENTICATE, "Bearer error=\"invalid_token\""));
            return;
        }
        errorWriter.write(
                request,
                response,
                HttpStatus.UNAUTHORIZED.value(),
                "AUTHENTICATION_REQUIRED",
                "Authentication required",
                List.<ApiErrorDetail>of(),
                Map.of(HttpHeaders.WWW_AUTHENTICATE, "Bearer"));
    }

    private boolean isTokenFailure(AuthenticationException exception) {
        Throwable current = exception;
        while (current != null) {
            if (current instanceof InvalidBearerTokenException) {
                return true;
            }
            if (current instanceof org.springframework.security.oauth2.jwt.JwtException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }
}
