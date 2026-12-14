package com.example.approval.dto.request;

import jakarta.validation.constraints.NotBlank;

/** Payload for assigning a REVIEWER to a request. */
public record AssignReviewerDto(@NotBlank(message = "Reviewer ID is required") String reviewerId) {
}
