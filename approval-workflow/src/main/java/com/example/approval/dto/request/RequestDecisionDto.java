package com.example.approval.dto.request;

import jakarta.validation.constraints.Size;

/** Optional payload for approving or rejecting a request. */
public record RequestDecisionDto(@Size(max = 1000) String reason) {
}
