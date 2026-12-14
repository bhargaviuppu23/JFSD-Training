package com.example.approval.dto.common;

import java.util.List;

/** Paginated response wrapper. */
public record PageResponseDto<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean last) {
}
