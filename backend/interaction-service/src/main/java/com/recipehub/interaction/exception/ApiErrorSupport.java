package com.recipehub.interaction.exception;

import java.time.Instant;
import java.util.List;

import jakarta.servlet.http.HttpServletRequest;

public final class ApiErrorSupport {

    private ApiErrorSupport() {
    }

    public static ApiError create(
            HttpServletRequest request,
            int status,
            String code,
            String message,
            List<ApiErrorDetail> details) {
        return new ApiError(
                Instant.now(),
                status,
                code,
                message,
                details == null ? List.of() : details,
                request.getRequestURI(),
                RequestIdResolver.resolve(request));
    }

    public static String codeForStatus(int status) {
        return switch (status) {
            case 400 -> "VALIDATION_FAILED";
            case 401 -> "AUTHENTICATION_REQUIRED";
            case 403 -> "FORBIDDEN";
            case 404 -> "RESOURCE_NOT_FOUND";
            case 405 -> "METHOD_NOT_ALLOWED";
            case 406 -> "NOT_ACCEPTABLE";
            case 409 -> "CONFLICT";
            case 415 -> "UNSUPPORTED_MEDIA_TYPE";
            case 429 -> "RATE_LIMITED";
            case 503 -> "DEPENDENCY_UNAVAILABLE";
            case 504 -> "GATEWAY_TIMEOUT";
            default -> status >= 500 ? "INTERNAL_ERROR" : "MALFORMED_REQUEST";
        };
    }

    public static String messageForStatus(int status) {
        return switch (status) {
            case 400 -> "Request validation failed";
            case 401 -> "Authentication required";
            case 403 -> "Forbidden";
            case 404 -> "Resource not found";
            case 405 -> "Method not allowed";
            case 406 -> "Not acceptable";
            case 409 -> "Conflict";
            case 415 -> "Unsupported media type";
            case 429 -> "Too many requests";
            case 503 -> "Service unavailable";
            case 504 -> "Gateway timeout";
            default -> status >= 500 ? "Unexpected server error" : "Malformed request";
        };
    }
}
