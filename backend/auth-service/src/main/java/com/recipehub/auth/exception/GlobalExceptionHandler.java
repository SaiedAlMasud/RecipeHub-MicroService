package com.recipehub.auth.exception;

import java.util.ArrayList;
import java.util.List;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;

import com.recipehub.auth.login.InvalidCredentialsException;
import com.recipehub.auth.profile.InvalidTokenSubjectException;
import com.recipehub.auth.refresh.InvalidRefreshTokenException;
import com.recipehub.auth.refresh.RefreshConflictException;
import com.recipehub.auth.refresh.RefreshTokenReusedException;
import com.recipehub.auth.registration.DuplicateEmailException;
import com.recipehub.auth.throttle.RateLimitedException;
import com.recipehub.auth.token.RefreshCookieWriter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private final RefreshCookieWriter refreshCookieWriter;

    public GlobalExceptionHandler(RefreshCookieWriter refreshCookieWriter) {
        this.refreshCookieWriter = refreshCookieWriter;
    }

    @ExceptionHandler(InvalidRefreshTokenException.class)
    ResponseEntity<Object> handleInvalidRefreshToken(
            InvalidRefreshTokenException exception, WebRequest request) {
        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.SET_COOKIE, refreshCookieWriter.clearCookieHeader());
        return error(HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN", "Invalid refresh token",
                List.of(), headers, request);
    }

    @ExceptionHandler(RefreshTokenReusedException.class)
    ResponseEntity<Object> handleRefreshTokenReused(
            RefreshTokenReusedException exception, WebRequest request) {
        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.SET_COOKIE, refreshCookieWriter.clearCookieHeader());
        return error(HttpStatus.UNAUTHORIZED, "REFRESH_TOKEN_REUSED", "Invalid refresh token",
                List.of(), headers, request);
    }

    @ExceptionHandler(RefreshConflictException.class)
    ResponseEntity<Object> handleRefreshConflict(
            RefreshConflictException exception, WebRequest request) {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.RETRY_AFTER, "1");
        return error(HttpStatus.CONFLICT, "REFRESH_CONFLICT", "Refresh conflict",
                List.of(), headers, request);
    }

    @ExceptionHandler(ValidationFailedException.class)
    ResponseEntity<Object> handleValidationFailed(
            ValidationFailedException exception, WebRequest request) {
        return error(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Request validation failed",
                exception.getDetails(), new HttpHeaders(), request);
    }

    @ExceptionHandler(InvalidTokenSubjectException.class)
    ResponseEntity<Object> handleInvalidTokenSubject(
            InvalidTokenSubjectException exception, WebRequest request) {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.WWW_AUTHENTICATE, "Bearer error=\"invalid_token\"");
        return error(HttpStatus.UNAUTHORIZED, "INVALID_TOKEN", "Invalid access token",
                List.of(), headers, request);
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<Object> handleAccessDenied(AccessDeniedException exception, WebRequest request) {
        return error(HttpStatus.FORBIDDEN, "FORBIDDEN", "Forbidden",
                List.of(), new HttpHeaders(), request);
    }

    @ExceptionHandler(AuthenticationException.class)
    ResponseEntity<Object> handleAuthentication(AuthenticationException exception, WebRequest request) {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        return error(HttpStatus.UNAUTHORIZED, "AUTHENTICATION_REQUIRED", "Authentication required",
                List.of(), headers, request);
    }

    @ExceptionHandler(DuplicateEmailException.class)
    ResponseEntity<Object> handleDuplicateEmail(DuplicateEmailException exception, WebRequest request) {
        return error(HttpStatus.CONFLICT, "EMAIL_ALREADY_EXISTS", "Email already exists",
                List.of(), new HttpHeaders(), request);
    }

    @ExceptionHandler(InvalidCredentialsException.class)
    ResponseEntity<Object> handleInvalidCredentials(
            InvalidCredentialsException exception, WebRequest request) {
        return error(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid email or password",
                List.of(), new HttpHeaders(), request);
    }

    @ExceptionHandler(RateLimitedException.class)
    ResponseEntity<Object> handleRateLimited(
            RateLimitedException exception, WebRequest request) {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.RETRY_AFTER,
                Long.toString(exception.getRetryAfterSeconds()));
        return error(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", "Too many requests",
                List.of(), headers, request);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    ResponseEntity<Object> handleConstraintViolation(
            ConstraintViolationException exception, WebRequest request) {
        List<ApiErrorDetail> details = exception.getConstraintViolations().stream()
                .map(violation -> new ApiErrorDetail(
                        simplePropertyName(violation.getPropertyPath().toString()),
                        violation.getMessage()))
                .toList();
        return error(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Request validation failed",
                details, new HttpHeaders(), request);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Object> handleUnexpected(Exception exception, WebRequest request) {
        HttpServletRequest servletRequest = servletRequest(request);
        String requestId = RequestIdResolver.resolve(servletRequest);
        log.error("Unhandled exception [requestId={}, path={}]",
                requestId, servletRequest.getRequestURI(), exception);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "Unexpected server error",
                List.of(), new HttpHeaders(), request);
    }

    @Override
    protected ResponseEntity<Object> handleHttpRequestMethodNotSupported(
            HttpRequestMethodNotSupportedException exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        return error(HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED", "Method not allowed",
                List.of(), headers, request);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMediaTypeNotSupported(
            HttpMediaTypeNotSupportedException exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        return error(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA_TYPE",
                "Unsupported media type", List.of(), headers, request);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMediaTypeNotAcceptable(
            HttpMediaTypeNotAcceptableException exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        return error(HttpStatus.NOT_ACCEPTABLE, "NOT_ACCEPTABLE", "Not acceptable",
                List.of(), headers, request);
    }

    @Override
    protected ResponseEntity<Object> handleMissingServletRequestParameter(
            MissingServletRequestParameterException exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        List<ApiErrorDetail> details = List.of(
                new ApiErrorDetail(exception.getParameterName(), "is required"));
        return error(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Request validation failed",
                details, headers, request);
    }

    @Override
    protected ResponseEntity<Object> handleMissingServletRequestPart(
            MissingServletRequestPartException exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        List<ApiErrorDetail> details = List.of(
                new ApiErrorDetail(exception.getRequestPartName(), "is required"));
        return error(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Request validation failed",
                details, headers, request);
    }

    @Override
    protected ResponseEntity<Object> handleServletRequestBindingException(
            ServletRequestBindingException exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        List<ApiErrorDetail> details = List.of();
        if (exception instanceof MissingRequestHeaderException missingHeader) {
            details = List.of(new ApiErrorDetail(missingHeader.getHeaderName(), "is required"));
        }
        return error(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Request validation failed",
                details, headers, request);
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        List<ApiErrorDetail> details = new ArrayList<>();
        exception.getBindingResult().getFieldErrors().forEach(error -> details.add(
                new ApiErrorDetail(error.getField(), safeMessage(error.getDefaultMessage()))));
        exception.getBindingResult().getGlobalErrors().forEach(error -> details.add(
                new ApiErrorDetail(error.getObjectName(), safeMessage(error.getDefaultMessage()))));
        return error(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Request validation failed",
                details, headers, request);
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(
            HandlerMethodValidationException exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        List<ApiErrorDetail> details = new ArrayList<>();
        for (ParameterValidationResult result : exception.getParameterValidationResults()) {
            String field = parameterName(result.getMethodParameter());
            for (MessageSourceResolvable error : result.getResolvableErrors()) {
                details.add(new ApiErrorDetail(field, safeMessage(error.getDefaultMessage())));
            }
        }
        for (MessageSourceResolvable error : exception.getCrossParameterValidationResults()) {
            details.add(new ApiErrorDetail("request", safeMessage(error.getDefaultMessage())));
        }
        return error(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Request validation failed",
                details, headers, request);
    }

    @Override
    protected ResponseEntity<Object> handleNoHandlerFoundException(
            NoHandlerFoundException exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        return error(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "Resource not found",
                List.of(), headers, request);
    }

    @Override
    protected ResponseEntity<Object> handleNoResourceFoundException(
            NoResourceFoundException exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        return error(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "Resource not found",
                List.of(), headers, request);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        Throwable current = exception;
        while (current != null) {
            if (current instanceof tools.jackson.databind.exc.UnrecognizedPropertyException unrecognized) {
                String field = unrecognized.getPropertyName();
                List<ApiErrorDetail> details = List.of(new ApiErrorDetail(
                        field == null || field.isBlank() ? "request" : field,
                        "is not allowed"));
                return error(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                        "Request validation failed", details, headers, request);
            }
            current = current.getCause();
        }
        return error(HttpStatus.BAD_REQUEST, "MALFORMED_REQUEST", "Malformed request body",
                List.of(), headers, request);
    }

    @Override
    protected ResponseEntity<Object> handleTypeMismatch(
            TypeMismatchException exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        List<ApiErrorDetail> details = List.of();
        if (exception instanceof MethodArgumentTypeMismatchException typeMismatch) {
            details = List.of(new ApiErrorDetail(typeMismatch.getName(), "invalid value"));
        }
        return error(HttpStatus.BAD_REQUEST, "MALFORMED_REQUEST", "Malformed request parameter",
                details, headers, request);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception exception,
            Object body,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        int statusValue = status.value();
        return error(status, ApiErrorSupport.codeForStatus(statusValue),
                ApiErrorSupport.messageForStatus(statusValue), List.of(), headers, request);
    }

    private ResponseEntity<Object> error(
            HttpStatusCode status,
            String code,
            String message,
            List<ApiErrorDetail> details,
            HttpHeaders headers,
            WebRequest request) {
        HttpServletRequest servletRequest = servletRequest(request);
        String requestId = RequestIdResolver.resolve(servletRequest);
        ResponseEntity.BodyBuilder builder = ResponseEntity.status(status);
        if (headers != null) {
            builder.headers(headers);
        }
        builder.contentType(MediaType.APPLICATION_JSON);
        builder.header(RequestIdResolver.HEADER, requestId);
        builder.header(HttpHeaders.CACHE_CONTROL, "no-store");
        return builder.body(ApiErrorSupport.create(
                servletRequest, status.value(), code, message, details));
    }

    private HttpServletRequest servletRequest(WebRequest request) {
        return ((ServletWebRequest) request).getRequest();
    }

    private String parameterName(MethodParameter parameter) {
        return simplePropertyName(parameter.getParameterName());
    }

    private String simplePropertyName(String name) {
        if (name == null || name.isBlank()) {
            return "parameter";
        }
        int separator = name.lastIndexOf('.');
        return separator >= 0 ? name.substring(separator + 1) : name;
    }

    private String safeMessage(String message) {
        return (message == null || message.isBlank()) ? "is invalid" : message;
    }
}
