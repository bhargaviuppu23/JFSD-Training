package com.example.approval.dto.user;

import com.example.approval.model.enums.Role;
import jakarta.validation.constraints.NotNull;

/** Payload for changing a user's role. */
public record UpdateUserRoleDto(@NotNull(message = "Role is required") Role role) {
}
