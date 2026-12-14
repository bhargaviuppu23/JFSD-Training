package com.example.approval.dto.request;

import com.example.approval.model.enums.HistoryAction;
import com.example.approval.model.enums.RequestStatus;
import java.time.Instant;

/** Audit history entry view in a request response. */
public record HistoryEntryResponseDto(
        HistoryAction action,
        RequestStatus fromStatus,
        RequestStatus toStatus,
        RequestActorDto performedBy,
        String remarks,
        Instant at) {
}
