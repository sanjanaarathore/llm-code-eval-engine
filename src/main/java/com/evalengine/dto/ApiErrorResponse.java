package com.evalengine.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public record ApiErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String code,
        String message,
        Map<String, List<String>> fieldErrors
) {
    public ApiErrorResponse(int status, String error, String message, Map<String, List<String>> fieldErrors) {
        this(Instant.now(), status, error, "HTTP_" + status, message, fieldErrors);
    }
}
