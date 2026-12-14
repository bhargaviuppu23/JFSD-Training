package com.example.approval.dto.request;

import java.time.Instant;

/** SLA tracking view in a request response. */
public record SlaResponseDto(
        Instant dueAt,
        Boolean breached,
        Instant breachedAt) {
}
