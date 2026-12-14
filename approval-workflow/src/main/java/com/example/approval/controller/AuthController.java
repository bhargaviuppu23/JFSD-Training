package com.example.approval.controller;

import com.example.approval.dto.auth.LoginRequestDto;
import com.example.approval.dto.auth.LoginResponseDto;
import com.example.approval.dto.auth.RegisterRequestDto;
import com.example.approval.dto.common.ApiResponse;
import com.example.approval.dto.user.UserResponseDto;
import com.example.approval.mapper.DtoMapper;
import com.example.approval.model.User;
import com.example.approval.security.JwtAuthenticationFilter;
import com.example.approval.security.JwtService;
import com.example.approval.security.UserPrincipal;
import com.example.approval.service.AuthService;
import com.example.approval.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentication", description = "CSRF initialization, registration, login, logout, and current user")
public class AuthController {

    private final AuthService authService;
    private final UserService userService;
    private final JwtService jwtService;
    private final boolean secureCookie;

    public AuthController(AuthService authService, UserService userService, JwtService jwtService,
                          @Value("${app.cookie.secure:false}") boolean secureCookie) {
        this.authService = authService;
        this.userService = userService;
        this.jwtService = jwtService;
        this.secureCookie = secureCookie;
    }

    @GetMapping("/csrf")
    @Operation(summary = "Issue CSRF token cookie (XSRF-TOKEN) and return token value")
    public Map<String, String> csrf(CsrfToken token) {
        return Map.of(
                "headerName", token.getHeaderName(),
                "token", token.getToken());
    }

    @PostMapping("/register")
    @SecurityRequirement(name = "csrfToken")
    @Operation(summary = "Register a new USER account (requires X-XSRF-TOKEN header)")
    public ResponseEntity<ApiResponse<UserResponseDto>> register(@Valid @RequestBody RegisterRequestDto dto) {
        User user = authService.register(dto);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Registration successful", DtoMapper.user(user)));
    }

    @PostMapping("/login")
    @SecurityRequirement(name = "csrfToken")
    @Operation(summary = "Authenticate and store JWT in HttpOnly accessToken cookie (requires X-XSRF-TOKEN header)")
    public ResponseEntity<ApiResponse<LoginResponseDto>> login(@Valid @RequestBody LoginRequestDto dto) {
        UserPrincipal principal = authService.login(dto);
        String token = jwtService.generateToken(principal);

        ResponseCookie cookie = accessTokenCookie(token, Duration.ofMillis(jwtService.getExpirationMs()));
        LoginResponseDto body = new LoginResponseDto(DtoMapper.user(principal.getUser()));

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(ApiResponse.success("Login successful", body));
    }

    @PostMapping("/logout")
    @SecurityRequirement(name = "cookieAuth")
    @SecurityRequirement(name = "csrfToken")
    @Operation(summary = "Logout and clear the HttpOnly accessToken cookie")
    public ResponseEntity<ApiResponse<String>> logout() {
        ResponseCookie cookie = accessTokenCookie("", Duration.ZERO);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(ApiResponse.success("Logged out", "Access cookie cleared"));
    }

    @GetMapping("/me")
    @SecurityRequirement(name = "cookieAuth")
    @Operation(summary = "Get the currently authenticated user's profile")
    public ApiResponse<UserResponseDto> me(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success("Current user", DtoMapper.user(userService.get(principal.getId())));
    }

    private ResponseCookie accessTokenCookie(String value, Duration maxAge) {
        return ResponseCookie.from(JwtAuthenticationFilter.ACCESS_TOKEN_COOKIE, value)
                .httpOnly(true)
                .secure(secureCookie)
                .sameSite("Lax")
                .path("/")
                .maxAge(maxAge)
                .build();
    }
}
