package com.example.approval.dto.common;

import java.time.Instant;
import java.util.Map;

/** Standard error response envelope. */
public record ApiErrorResponse(
        boolean success,
        String message,
        int status,
        String path,
        Instant timestamp,
        Map<String, String> errors) {
}
