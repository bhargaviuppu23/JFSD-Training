package com.example.approval.dto.request;

import com.example.approval.model.enums.RequestCategory;
import com.example.approval.model.enums.RequestPriority;
import com.example.approval.model.enums.RequestStatus;

/** Filtering, sorting, and pagination criteria for listing requests. */
public record RequestSearchDto(
        RequestStatus status,
        RequestPriority priority,
        RequestCategory category,
        String createdByUserId,
        String assignedReviewerId,
        Boolean archived,
        String search,
        Integer page,
        Integer size,
        String sortBy,
        String sortDir) {
}
