package com.example.approval.dto.request;

import com.example.approval.model.enums.RequestCategory;
import com.example.approval.model.enums.RequestPriority;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Payload for creating a new DRAFT approval request. */
public record CreateRequestDto(
        @NotBlank(message = "Title is required") @Size(max = 120) String title,
        @NotBlank(message = "Description is required") @Size(max = 2000) String description,
        @NotNull(message = "Category is required") RequestCategory category,
        @NotNull(message = "Priority is required") RequestPriority priority) {
}
