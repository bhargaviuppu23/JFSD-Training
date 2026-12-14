package com.example.approval.dto.request;

import com.example.approval.model.enums.RequestCategory;
import com.example.approval.model.enums.RequestPriority;
import com.example.approval.model.enums.RequestStatus;
import java.time.Instant;
import java.util.List;

/** Full approval request response view. */
public record RequestResponseDto(
        String id,
        String requestNo,
        String title,
        String description,
        RequestCategory category,
        RequestPriority priority,
        RequestStatus status,
        RequestActorDto createdBy,
        RequestActorDto assignedReviewer,
        Instant submittedAt,
        SlaResponseDto sla,
        Instant escalatedAt,
        DecisionResponseDto decision,
        Instant closedAt,
        Boolean archived,
        Instant archivedAt,
        Boolean deleted,
        Instant deletedAt,
        List<HistoryEntryResponseDto> history,
        Instant createdAt,
        Instant updatedAt,
        Long version) {
}
