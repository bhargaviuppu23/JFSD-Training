package com.example.approval.controller;

import com.example.approval.dto.common.ApiResponse;
import com.example.approval.dto.common.PageResponseDto;
import com.example.approval.dto.user.CreateUserRequestDto;
import com.example.approval.dto.user.UpdateUserRequestDto;
import com.example.approval.dto.user.UpdateUserRoleDto;
import com.example.approval.dto.user.UserResponseDto;
import com.example.approval.mapper.DtoMapper;
import com.example.approval.model.enums.Role;
import com.example.approval.security.UserPrincipal;
import com.example.approval.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
@SecurityRequirement(name = "cookieAuth")
@SecurityRequirement(name = "csrfToken")
@Tag(name = "Users", description = "User profile and ADMIN user management endpoints")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/me")
    @Operation(summary = "Get current authenticated user's profile")
    public ApiResponse<UserResponseDto> me(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success("Current user", DtoMapper.user(userService.get(principal.getId())));
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "List users with filtering, sorting, and pagination (ADMIN)")
    public ApiResponse<PageResponseDto<UserResponseDto>> list(
            @RequestParam(required = false) Role role,
            @RequestParam(required = false) Boolean active,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") Integer page,
            @RequestParam(defaultValue = "20") Integer size,
            @RequestParam(defaultValue = "name") String sortBy,
            @RequestParam(defaultValue = "asc") String sortDir) {
        return ApiResponse.success("Users fetched",
                userService.list(role, active, search, page, size, sortBy, sortDir));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Get a user by ID (ADMIN)")
    public ApiResponse<UserResponseDto> get(@PathVariable String id) {
        return ApiResponse.success("User fetched", DtoMapper.user(userService.get(id)));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Create a user with a specified role (ADMIN)")
    public ResponseEntity<ApiResponse<UserResponseDto>> create(@Valid @RequestBody CreateUserRequestDto dto) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("User created", userService.create(dto)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Update user name and email (ADMIN)")
    public ApiResponse<UserResponseDto> update(@PathVariable String id,
                                               @Valid @RequestBody UpdateUserRequestDto dto) {
        return ApiResponse.success("User updated", userService.update(id, dto));
    }

    @PatchMapping("/{id}/activate")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Activate a user account (ADMIN)")
    public ApiResponse<UserResponseDto> activate(@PathVariable String id) {
        return ApiResponse.success("User activated", userService.setActive(id, true));
    }

    @PatchMapping("/{id}/deactivate")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Deactivate a user account (ADMIN)")
    public ApiResponse<UserResponseDto> deactivate(@PathVariable String id) {
        return ApiResponse.success("User deactivated", userService.setActive(id, false));
    }

    @PatchMapping("/{id}/role")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Change a user's role (ADMIN; cannot change own role)")
    public ApiResponse<UserResponseDto> changeRole(@PathVariable String id,
                                                   @Valid @RequestBody UpdateUserRoleDto dto,
                                                   @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success("User role updated", userService.changeRole(id, dto, principal));
    }
}
