package com.example.approval.dto.user;

import com.example.approval.model.enums.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Admin-only payload to create a user with an explicit role. */
public record CreateUserRequestDto(
        @NotBlank(message = "Name is required") @Size(max = 100) String name,
        @NotBlank(message = "Email is required") @Email(message = "Invalid email format") @Size(max = 180) String email,
        @NotBlank(message = "Password is required") @Size(min = 8, max = 100) String password,
        @NotNull(message = "Role is required") Role role) {
}
