package com.recipehub.interaction.exception;

import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

public record ApiError(
        Instant timestamp,
        int status,
        String code,
        String message,
        @JsonInclude(JsonInclude.Include.NON_EMPTY) List<ApiErrorDetail> details,
        String path,
        String requestId) {
}
