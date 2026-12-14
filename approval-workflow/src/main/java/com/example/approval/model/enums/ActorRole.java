package com.example.approval.model.enums;

/**
 * Role recorded on embedded request actors (decision.by.role, history[].performedBy.role).
 * Kept separate from Role so users can never be assigned the SYSTEM role.
 */
public enum ActorRole {
    ADMIN,
    REVIEWER,
    USER,
    SYSTEM;

    public static ActorRole from(Role role) {
        return ActorRole.valueOf(role.name());
    }
}
