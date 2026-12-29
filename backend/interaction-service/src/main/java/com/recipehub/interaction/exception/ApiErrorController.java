package com.recipehub.interaction.exception;

import java.util.List;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;

import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ApiErrorController implements ErrorController {

    @RequestMapping("/error")
    public ResponseEntity<ApiError> handleError(HttpServletRequest request) {
        int statusValue = statusCode(request);
        String path = errorRequestUri(request);
        ApiError error = ApiErrorSupport.create(
                request,
                statusValue,
                ApiErrorSupport.codeForStatus(statusValue),
                ApiErrorSupport.messageForStatus(statusValue),
                List.of());
        return ResponseEntity.status(HttpStatusCode.valueOf(statusValue))
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .header(RequestIdResolver.HEADER, error.requestId())
                .body(new ApiError(
                        error.timestamp(),
                        error.status(),
                        error.code(),
                        error.message(),
                        error.details(),
                        path,
                        error.requestId()));
    }

    private int statusCode(HttpServletRequest request) {
        Object value = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        if (value instanceof Integer status && status >= 400 && status <= 599) {
            return status;
        }
        return HttpStatus.INTERNAL_SERVER_ERROR.value();
    }

    private String errorRequestUri(HttpServletRequest request) {
        Object value = request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI);
        if (value instanceof String path && !path.isBlank()) {
            return path;
        }
        return request.getRequestURI();
    }
}
