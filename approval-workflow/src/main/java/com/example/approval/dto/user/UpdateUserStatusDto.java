package com.example.approval.dto.user;

import jakarta.validation.constraints.NotNull;

/** Payload for toggling a user's active flag. */
public record UpdateUserStatusDto(@NotNull(message = "Active flag is required") Boolean active) {
}
