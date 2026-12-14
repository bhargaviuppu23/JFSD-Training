package com.example.approval.service;

import com.example.approval.dto.common.PageResponseDto;
import com.example.approval.dto.user.CreateUserRequestDto;
import com.example.approval.dto.user.UpdateUserRequestDto;
import com.example.approval.dto.user.UpdateUserRoleDto;
import com.example.approval.dto.user.UserResponseDto;
import com.example.approval.exception.ConflictException;
import com.example.approval.exception.ForbiddenException;
import com.example.approval.exception.ResourceNotFoundException;
import com.example.approval.mapper.DtoMapper;
import com.example.approval.model.User;
import com.example.approval.model.enums.Role;
import com.example.approval.repository.UserRepository;
import com.example.approval.security.UserPrincipal;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Stream;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/** User management operations (primarily for ADMIN). */
@Service
public class UserService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository users, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
    }

    public User get(String id) {
        return users.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    public UserResponseDto create(CreateUserRequestDto dto) {
        String normalizedEmail = dto.email().trim().toLowerCase();
        if (users.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ConflictException("Email is already registered");
        }
        Instant now = Instant.now();
        User user = new User();
        user.setName(dto.name().trim());
        user.setEmail(normalizedEmail);
        user.setPasswordHash(passwordEncoder.encode(dto.password()));
        user.setRole(dto.role());
        user.setActive(true);
        user.setActiveRequestCount(0);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        user.setVersion(0L);
        return DtoMapper.user(users.save(user));
    }

    public PageResponseDto<UserResponseDto> list(Role role, Boolean active, String search,
                                                 Integer page, Integer size,
                                                 String sortBy, String sortDir) {
        int p = Math.max(0, page == null ? 0 : page);
        int n = Math.min(100, Math.max(1, size == null ? 20 : size));

        Stream<User> stream = users.findAll().stream();
        if (role != null) {
            stream = stream.filter(u -> u.getRole() == role);
        }
        if (active != null) {
            stream = stream.filter(u -> Boolean.TRUE.equals(u.getActive()) == active);
        }
        if (search != null && !search.isBlank()) {
            String term = search.trim().toLowerCase(Locale.ROOT);
            stream = stream.filter(u ->
                    (u.getName() != null && u.getName().toLowerCase(Locale.ROOT).contains(term))
                    || (u.getEmail() != null && u.getEmail().toLowerCase(Locale.ROOT).contains(term)));
        }

        Comparator<User> comparator = resolveSort(sortBy, sortDir);
        List<UserResponseDto> all = stream.sorted(comparator).map(DtoMapper::user).toList();

        int from = Math.min(p * n, all.size());
        int to = Math.min(from + n, all.size());
        int totalPages = (int) Math.ceil((double) all.size() / n);
        return new PageResponseDto<>(all.subList(from, to), p, n, all.size(), totalPages,
                p >= Math.max(0, totalPages - 1));
    }

    public UserResponseDto update(String id, UpdateUserRequestDto dto) {
        User user = get(id);
        String normalizedEmail = dto.email().trim().toLowerCase();
        users.findByEmailIgnoreCase(normalizedEmail)
                .filter(existing -> !existing.getId().equals(id))
                .ifPresent(existing -> {
                    throw new ConflictException("Email is already in use");
                });
        user.setName(dto.name().trim());
        user.setEmail(normalizedEmail);
        touch(user);
        return DtoMapper.user(users.save(user));
    }

    public UserResponseDto setActive(String id, boolean active) {
        User user = get(id);
        user.setActive(active);
        touch(user);
        return DtoMapper.user(users.save(user));
    }

    public UserResponseDto changeRole(String id, UpdateUserRoleDto dto, UserPrincipal actingAdmin) {
        if (actingAdmin != null && id.equals(actingAdmin.getId())) {
            throw new ForbiddenException("Administrators cannot change their own role");
        }
        User user = get(id);
        user.setRole(dto.role());
        touch(user);
        return DtoMapper.user(users.save(user));
    }

    private Comparator<User> resolveSort(String sortBy, String sortDir) {
        Comparator<User> base = switch (sortBy == null ? "name" : sortBy) {
            case "createdAt" -> Comparator.comparing(User::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder()));
            case "email" -> Comparator.comparing(User::getEmail, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));
            case "role" -> Comparator.comparing(u -> u.getRole() == null ? "" : u.getRole().name());
            case "activeRequestCount" -> Comparator.comparing(
                    u -> Objects.requireNonNullElse(u.getActiveRequestCount(), 0));
            default -> Comparator.comparing(User::getName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));
        };
        return "desc".equalsIgnoreCase(sortDir) ? base.reversed() : base;
    }

    private void touch(User user) {
        user.setUpdatedAt(Instant.now());
        user.setVersion(Objects.requireNonNullElse(user.getVersion(), 0L) + 1);
    }
}
