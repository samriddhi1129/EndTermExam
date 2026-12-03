package com.overlayguard.backend.dto.common;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.Map;

/**
 * Standardized error payload returned by exception handlers and security filters.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiErrorResponse(
    boolean success,
    int status,
    String error,
    String message,
    String path,
    Map<String, String> fieldErrors,
    Instant timestamp
) {
    public static ApiErrorResponse of(int status, String error, String message, String path) {
        return new ApiErrorResponse(false, status, error, message, path, null, Instant.now());
    }

    public static ApiErrorResponse validation(
        int status,
        String error,
        String message,
        String path,
        Map<String, String> fieldErrors
    ) {
        return new ApiErrorResponse(false, status, error, message, path, fieldErrors, Instant.now());
    }
}
