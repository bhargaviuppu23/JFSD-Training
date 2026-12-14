package com.example.approval.dto.request;

import com.example.approval.model.enums.ActorRole;

/** Actor reference embedded in request responses. */
public record RequestActorDto(
        String userId,
        String name,
        ActorRole role) {
}
