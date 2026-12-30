package com.recipehub.interaction.exception;

import java.util.List;

public class ValidationFailedException extends RuntimeException {

    private final List<ApiErrorDetail> details;

    public ValidationFailedException(List<ApiErrorDetail> details) {
        super("Request validation failed");
        this.details = List.copyOf(details);
    }

    public ValidationFailedException(String field, String message) {
        this(List.of(new ApiErrorDetail(field, message)));
    }

    public List<ApiErrorDetail> getDetails() {
        return details;
    }
}
