package com.ridehailing.model.ride;

import com.ridehailing.model.common.Money;
import com.ridehailing.model.user.Captain;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Immutable cancellation or no-show fee stored on a customer and carried forward
 * to their next paid ride, where it is credited to the captain who lost their time.
 */
public final class OutstandingFee {

    private final String rideId;
    private final Money amount;
    private final Captain owedToCaptain;
    private final CancellationReason reason;
    private final LocalDateTime createdAt;

    public OutstandingFee(String rideId, Money amount, Captain owedToCaptain,
                          CancellationReason reason, LocalDateTime createdAt) {
        if (rideId == null || rideId.isBlank()) {
            throw new IllegalArgumentException("Ride ID cannot be blank");
        }
        this.rideId = rideId;
        this.amount = Objects.requireNonNull(amount, "Fee amount cannot be null");
        if (!amount.isGreaterThan(Money.ZERO)) {
            throw new IllegalArgumentException("Outstanding fee must be positive: " + amount);
        }
        this.owedToCaptain = Objects.requireNonNull(owedToCaptain, "Owed captain cannot be null");
        this.reason = Objects.requireNonNull(reason, "Reason cannot be null");
        this.createdAt = Objects.requireNonNull(createdAt, "Created time cannot be null");
    }

    public String getRideId() {
        return rideId;
    }

    public Money getAmount() {
        return amount;
    }

    public Captain getOwedToCaptain() {
        return owedToCaptain;
    }

    public CancellationReason getReason() {
        return reason;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    @Override
    public String toString() {
        return reason + " (" + rideId + "): " + amount + " -> " + owedToCaptain.getId();
    }
}
