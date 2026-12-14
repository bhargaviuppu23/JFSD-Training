package com.example.approval.dto.user;

import com.example.approval.model.enums.Role;
import java.time.Instant;

/** Safe user representation without passwordHash. */
public record UserResponseDto(
        String id,
        String name,
        String email,
        Role role,
        boolean active,
        int activeRequestCount,
        Instant lastLoginAt,
        Instant createdAt,
        Instant updatedAt) {
}
