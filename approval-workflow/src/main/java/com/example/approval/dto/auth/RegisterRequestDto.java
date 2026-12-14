package com.example.approval.dto.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Self-registration request payload. Role is assigned server-side as USER. */
public record RegisterRequestDto(
        @NotBlank(message = "Name is required") @Size(max = 100) String name,
        @NotBlank(message = "Email is required") @Email(message = "Invalid email format") @Size(max = 180) String email,
        @NotBlank(message = "Password is required") @Size(min = 8, max = 100, message = "Password must be 8-100 characters") String password) {
}
