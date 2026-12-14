package com.ridehailing.model.ride;

/**
 * State machine statuses of a Ride.
 */
public enum RideStatus {

    REQUESTED("Requested", true),
    CAPTAIN_ASSIGNED("Captain Assigned", true),
    CAPTAIN_ARRIVED("Captain Arrived", true),
    IN_PROGRESS("In Progress", true),
    PAYMENT_PENDING("Payment Pending", false),
    COMPLETED("Completed", false),
    CANCELLED("Cancelled", false);

    private final String label;
    private final boolean active;

    RideStatus(String label, boolean active) {
        this.label = label;
        this.active = active;
    }

    public String getLabel() {
        return label;
    }

    public boolean isActive() {
        return active;
    }

    public boolean canBeCancelled() {
        return this == REQUESTED || this == CAPTAIN_ASSIGNED || this == CAPTAIN_ARRIVED;
    }
}
