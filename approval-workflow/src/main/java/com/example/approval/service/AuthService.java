package com.example.approval.service;

import com.example.approval.dto.auth.LoginRequestDto;
import com.example.approval.dto.auth.RegisterRequestDto;
import com.example.approval.exception.ConflictException;
import com.example.approval.model.User;
import com.example.approval.model.enums.Role;
import com.example.approval.repository.UserRepository;
import com.example.approval.security.UserPrincipal;
import java.time.Instant;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/** Handles user registration and BCrypt credential authentication. */
@Service
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder,
                       AuthenticationManager authenticationManager) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
    }

    /** Self-registration always creates an active USER account. */
    public User register(RegisterRequestDto dto) {
        String normalizedEmail = dto.email().trim().toLowerCase();
        if (users.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ConflictException("Email is already registered");
        }
        Instant now = Instant.now();
        User user = new User();
        user.setName(dto.name().trim());
        user.setEmail(normalizedEmail);
        user.setPasswordHash(passwordEncoder.encode(dto.password()));
        user.setRole(Role.USER);
        user.setActive(true);
        user.setActiveRequestCount(0);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        user.setVersion(0L);
        return users.save(user);
    }

    /** Authenticates credentials via Spring Security and updates lastLoginAt. */
    public UserPrincipal login(LoginRequestDto dto) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(dto.email().trim().toLowerCase(), dto.password()));
        UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();

        User user = principal.getUser();
        user.setLastLoginAt(Instant.now());
        users.save(user);
        return principal;
    }
}
