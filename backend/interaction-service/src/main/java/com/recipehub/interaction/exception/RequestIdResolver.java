package com.recipehub.interaction.exception;

import java.util.UUID;
import java.util.regex.Pattern;

import jakarta.servlet.http.HttpServletRequest;

public final class RequestIdResolver {

    public static final String HEADER = "X-Request-Id";

    private static final String ATTRIBUTE = RequestIdResolver.class.getName() + ".requestId";
    private static final Pattern REQUEST_ID_PATTERN = Pattern.compile("[A-Za-z0-9-]{1,64}");

    private RequestIdResolver() {
    }

    public static String resolve(HttpServletRequest request) {
        Object existing = request.getAttribute(ATTRIBUTE);
        if (existing instanceof String requestId) {
            return requestId;
        }
        String requestId = request.getHeader(HEADER);
        if (requestId == null || !REQUEST_ID_PATTERN.matcher(requestId).matches()) {
            requestId = UUID.randomUUID().toString();
        }
        request.setAttribute(ATTRIBUTE, requestId);
        return requestId;
    }
}
