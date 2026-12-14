package com.example.approval.dto.auth;

import com.example.approval.dto.user.UserResponseDto;

/** Login response payload. The JWT is sent solely in the HttpOnly accessToken cookie. */
public record LoginResponseDto(UserResponseDto user) {
}
