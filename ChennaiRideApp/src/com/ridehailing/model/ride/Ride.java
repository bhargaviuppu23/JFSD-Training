package com.ridehailing.model.ride;

import com.ridehailing.exception.InvalidOtpException;
import com.ridehailing.exception.InvalidRideStatusException;
import com.ridehailing.model.common.Location;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.payment.PaymentMethod;
import com.ridehailing.model.user.Captain;
import com.ridehailing.model.user.Customer;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Ride aggregate managing its lifecycle strictly via domain transition methods.
 * Exposes no public setStatus() method.
 */
public class Ride {

    private static int idCounter = 5001;

    private final String id;
    private final RideRequest request;
    private Captain captain;
    private RideStatus status;
    private final String otp;
    private int failedOtpAttempts;
    private final double surgeMultiplier;
    private final FareEstimate fareEstimate;

    private LocalDateTime assignedAt;
    private LocalDateTime expectedArrivalAt;
    private LocalDateTime arrivedAt;
    private LocalDateTime startedAt;
    private LocalDateTime legStartTime;
    private LocalDateTime expectedDropAt;
    private LocalDateTime completedAt;

    private Location currentLegStart;
    private Location currentPlannedDrop;
    private boolean destinationChanged;
    private boolean endedEarly;
    private boolean destinationReached;

    private final List<Location> routeLegs = new ArrayList<>();
    private final List<TimelineEntry> timeline = new ArrayList<>();

    private FareReceipt receipt;
    private PaymentMethod paidMethod;
    private CancellationReason cancellationReason;
    private Money cancellationFee = Money.ZERO;

    public Ride(RideRequest request, String otp, double surgeMultiplier,
                FareEstimate fareEstimate, LocalDateTime createdAt) {
        this.request = Objects.requireNonNull(request, "RideRequest cannot be null");
        if (otp == null || !otp.matches("\\d{4}")) {
            throw new IllegalArgumentException("OTP must be a 4-digit string: " + otp);
        }
        this.otp = otp;
        this.surgeMultiplier = surgeMultiplier;
        this.fareEstimate = Objects.requireNonNull(fareEstimate, "FareEstimate cannot be null");
        Objects.requireNonNull(createdAt, "Created timestamp cannot be null");

        this.id = "RIDE-" + (idCounter++);
        this.status = RideStatus.REQUESTED;
        this.currentLegStart = request.getPickup();
        this.currentPlannedDrop = request.getDrop();
        this.timeline.add(new TimelineEntry(createdAt, RideStatus.REQUESTED,
                "Ride requested: " + request.getPickup().getName() + " -> " + request.getDrop().getName()
                        + " (" + request.getVehicleType().getDisplayName() + ")"));
    }

    public String getId() {
        return id;
    }

    public RideRequest getRequest() {
        return request;
    }

    public Captain getCaptain() {
        return captain;
    }

    public RideStatus getStatus() {
        return status;
    }

    public double getSurgeMultiplier() {
        return surgeMultiplier;
    }

    public FareEstimate getFareEstimate() {
        return fareEstimate;
    }

    public LocalDateTime getAssignedAt() {
        return assignedAt;
    }

    public LocalDateTime getExpectedArrivalAt() {
        return expectedArrivalAt;
    }

    public LocalDateTime getArrivedAt() {
        return arrivedAt;
    }

    public LocalDateTime getStartedAt() {
        return startedAt;
    }

    public LocalDateTime getExpectedDropAt() {
        return expectedDropAt;
    }

    public LocalDateTime getCompletedAt() {
        return completedAt;
    }

    public Location getCurrentPlannedDrop() {
        return currentPlannedDrop;
    }

    public boolean isDestinationChanged() {
        return destinationChanged;
    }

    public boolean isEndedEarly() {
        return endedEarly;
    }

    public boolean isDestinationReached() {
        return destinationReached;
    }

    public FareReceipt getReceipt() {
        return receipt;
    }

    public PaymentMethod getPaidMethod() {
        return paidMethod;
    }

    public CancellationReason getCancellationReason() {
        return cancellationReason;
    }

    public Money getCancellationFee() {
        return cancellationFee;
    }

    public List<TimelineEntry> getTimeline() {
        return Collections.unmodifiableList(timeline);
    }

    public void assignCaptain(Captain captain, LocalDateTime at, LocalDateTime eta)
            throws InvalidRideStatusException {
        Objects.requireNonNull(captain, "Captain cannot be null");
        Objects.requireNonNull(at, "Assignment time cannot be null");
        Objects.requireNonNull(eta, "ETA cannot be null");
        if (this.status != RideStatus.REQUESTED) {
            throw new InvalidRideStatusException(
                    "Cannot assign captain when ride status is " + this.status);
        }
        if (captain.getVehicle().getType() != request.getVehicleType()) {
            throw new IllegalArgumentException(
                    "Captain vehicle type " + captain.getVehicle().getType()
                            + " does not match requested " + request.getVehicleType());
        }
        this.captain = captain;
        this.assignedAt = at;
        this.expectedArrivalAt = eta;
        this.status = RideStatus.CAPTAIN_ASSIGNED;
        this.timeline.add(new TimelineEntry(at, RideStatus.CAPTAIN_ASSIGNED,
                "Assigned to " + captain.getId() + " (" + captain.getName() + ", "
                        + captain.getVehicle().getRegistrationNumber() + "), ETA " + eta.toLocalTime()));
    }

    public void resetToRequestedForReassignment(LocalDateTime at, String note)
            throws InvalidRideStatusException {
        Objects.requireNonNull(at, "Time cannot be null");
        if (this.status != RideStatus.CAPTAIN_ASSIGNED) {
            throw new InvalidRideStatusException(
                    "Can only reassign from CAPTAIN_ASSIGNED, current: " + this.status);
        }
        this.captain = null;
        this.assignedAt = null;
        this.expectedArrivalAt = null;
        this.status = RideStatus.REQUESTED;
        this.timeline.add(new TimelineEntry(at, RideStatus.REQUESTED, note));
    }

    public void markArrived(LocalDateTime at) throws InvalidRideStatusException {
        Objects.requireNonNull(at, "Arrival time cannot be null");
        if (this.status != RideStatus.CAPTAIN_ASSIGNED) {
            throw new InvalidRideStatusException(
                    "Cannot mark arrived when ride status is " + this.status);
        }
        if (at.isBefore(expectedArrivalAt)) {
            throw new InvalidRideStatusException(
                    "Captain cannot arrive before ETA " + expectedArrivalAt.toLocalTime() + " (no teleporting)");
        }
        if (!captain.getLocation().isWithinMeters(request.getPickup(), 100.0)) {
            throw new InvalidRideStatusException(
                    "Captain must be within 100 m of pickup to mark arrived");
        }
        this.arrivedAt = at;
        this.status = RideStatus.CAPTAIN_ARRIVED;
        this.timeline.add(new TimelineEntry(at, RideStatus.CAPTAIN_ARRIVED,
                captain.getId() + " arrived at pickup " + request.getPickup().getName()));
    }

    public String revealOtpTo(Customer requester) {
        if (requester == null || !requester.equals(request.getCustomer())) {
            throw new IllegalArgumentException(
                    "Security check failed: only the ride's own customer may view the OTP");
        }
        return otp;
    }

    public void start(String enteredOtp, LocalDateTime at, long estimatedDropMinutes)
            throws InvalidRideStatusException, InvalidOtpException {
        Objects.requireNonNull(at, "Start time cannot be null");
        if (this.status != RideStatus.CAPTAIN_ARRIVED) {
            throw new InvalidRideStatusException(
                    "Cannot start ride when status is " + this.status);
        }
        if (!this.otp.equals(enteredOtp)) {
            this.failedOtpAttempts++;
            int attemptsLeft = 3 - this.failedOtpAttempts;
            if (attemptsLeft <= 0) {
                this.status = RideStatus.CANCELLED;
                this.cancellationReason = CancellationReason.OTP_FAILED;
                this.cancellationFee = Money.ZERO;
                this.timeline.add(new TimelineEntry(at, RideStatus.CANCELLED,
                        "Auto-cancelled after 3 wrong OTP attempts (no fee)"));
                throw new InvalidOtpException(0,
                        "Invalid OTP (0 attempts left). Ride auto-cancelled with no fee.");
            }
            this.timeline.add(new TimelineEntry(at, this.status,
                    "Wrong OTP entered (" + attemptsLeft + " attempt(s) remaining)"));
            throw new InvalidOtpException(attemptsLeft,
                    "Incorrect OTP. Attempts left: " + attemptsLeft);
        }

        this.status = RideStatus.IN_PROGRESS;
        this.startedAt = at;
        this.legStartTime = at;
        this.expectedDropAt = at.plusMinutes(Math.max(1L, estimatedDropMinutes));
        this.currentLegStart = request.getPickup();
        this.currentPlannedDrop = request.getDrop();
        this.routeLegs.clear();
        this.routeLegs.add(request.getPickup());
        this.timeline.add(new TimelineEntry(at, RideStatus.IN_PROGRESS,
                "OTP verified. Trip started toward " + currentPlannedDrop.getName()));
    }

    public void changeDestination(Location newDrop, LocalDateTime at, long newLegMinutes)
            throws InvalidRideStatusException {
        Objects.requireNonNull(newDrop, "New drop location cannot be null");
        Objects.requireNonNull(at, "Time cannot be null");
        if (this.status != RideStatus.IN_PROGRESS) {
            throw new InvalidRideStatusException(
                    "Destination can only be changed IN_PROGRESS, current: " + this.status);
        }
        if (this.destinationChanged) {
            throw new InvalidRideStatusException(
                    "Destination can only be changed once per ride");
        }
        if (this.destinationReached) {
            throw new InvalidRideStatusException(
                    "Destination already reached");
        }
        Location currentPos = interpolatePositionAt(at, "Mid-trip diversion");
        this.routeLegs.add(currentPos);
        this.currentLegStart = currentPos;
        this.currentPlannedDrop = newDrop;
        this.legStartTime = at;
        this.expectedDropAt = at.plusMinutes(Math.max(1L, newLegMinutes));
        this.destinationChanged = true;
        this.timeline.add(new TimelineEntry(at, RideStatus.IN_PROGRESS,
                "Destination changed to " + newDrop.getName() + " from " + currentPos));
    }

    public void endEarly(LocalDateTime at) throws InvalidRideStatusException {
        Objects.requireNonNull(at, "Time cannot be null");
        if (this.status != RideStatus.IN_PROGRESS) {
            throw new InvalidRideStatusException(
                    "Can only end early when IN_PROGRESS, current: " + this.status);
        }
        if (this.destinationReached) {
            throw new InvalidRideStatusException("Ride already reached destination");
        }
        Location currentPos = interpolatePositionAt(at, "Early stop near " + currentPlannedDrop.getName());
        this.routeLegs.add(currentPos);
        this.currentPlannedDrop = currentPos;
        this.expectedDropAt = at;
        this.endedEarly = true;
        this.destinationReached = true;
        this.timeline.add(new TimelineEntry(at, RideStatus.IN_PROGRESS,
                "Trip ended early at " + currentPos));
    }

    public void reachDestination(LocalDateTime at) throws InvalidRideStatusException {
        Objects.requireNonNull(at, "Time cannot be null");
        if (this.status != RideStatus.IN_PROGRESS) {
            throw new InvalidRideStatusException(
                    "Cannot reach destination when status is " + this.status);
        }
        if (this.destinationReached) {
            return;
        }
        if (at.isBefore(expectedDropAt)) {
            throw new InvalidRideStatusException(
                    "Cannot reach destination before expected time " + expectedDropAt.toLocalTime()
                            + " (no teleporting)");
        }
        this.routeLegs.add(currentPlannedDrop);
        this.destinationReached = true;
        this.timeline.add(new TimelineEntry(at, RideStatus.IN_PROGRESS,
                "Arrived at drop location " + currentPlannedDrop.getName()));
    }

    private Location interpolatePositionAt(LocalDateTime at, String label) {
        long totalSeconds = Duration.between(legStartTime, expectedDropAt).getSeconds();
        long elapsedSeconds = Duration.between(legStartTime, at).getSeconds();
        double fraction;
        if (totalSeconds <= 0) {
            fraction = 1.0;
        } else {
            fraction = Math.min(1.0, Math.max(0.1, (double) elapsedSeconds / totalSeconds));
        }
        return currentLegStart.pointTowards(currentPlannedDrop, fraction, label);
    }

    public double actualDistanceKm() {
        if (routeLegs.size() < 2) {
            return request.getEstimatedDistanceKm();
        }
        double total = 0.0;
        for (int i = 0; i < routeLegs.size() - 1; i++) {
            total += routeLegs.get(i).distanceTo(routeLegs.get(i + 1));
        }
        return total;
    }

    public void attachReceipt(FareReceipt receipt) {
        this.receipt = Objects.requireNonNull(receipt, "FareReceipt cannot be null");
    }

    public void markPaymentPending(LocalDateTime at, String reason) throws InvalidRideStatusException {
        Objects.requireNonNull(at, "Time cannot be null");
        if (this.status != RideStatus.IN_PROGRESS && this.status != RideStatus.PAYMENT_PENDING) {
            throw new InvalidRideStatusException(
                    "Cannot mark payment pending from status " + this.status);
        }
        this.status = RideStatus.PAYMENT_PENDING;
        this.timeline.add(new TimelineEntry(at, RideStatus.PAYMENT_PENDING, reason));
    }

    public void complete(PaymentMethod method, LocalDateTime at) throws InvalidRideStatusException {
        Objects.requireNonNull(method, "PaymentMethod cannot be null");
        Objects.requireNonNull(at, "Completion time cannot be null");
        if (this.status != RideStatus.IN_PROGRESS && this.status != RideStatus.PAYMENT_PENDING) {
            throw new InvalidRideStatusException(
                    "Cannot complete ride in status " + this.status);
        }
        if (this.receipt == null) {
            throw new InvalidRideStatusException("Cannot complete ride without an attached FareReceipt");
        }
        this.status = RideStatus.COMPLETED;
        this.paidMethod = method;
        this.completedAt = at;
        this.timeline.add(new TimelineEntry(at, RideStatus.COMPLETED,
                "Ride completed & paid via " + method.getDisplayName() + " (" + receipt.getTotal() + ")"));
    }

    public void cancel(CancellationReason reason, CancellationReason.Party party,
                       Money fee, LocalDateTime at) throws InvalidRideStatusException {
        Objects.requireNonNull(reason, "CancellationReason cannot be null");
        Objects.requireNonNull(party, "Party cannot be null");
        Objects.requireNonNull(at, "Cancellation time cannot be null");
        if (!this.status.canBeCancelled()) {
            throw new InvalidRideStatusException(
                    "Ride in status " + this.status + " cannot be cancelled");
        }
        if (!reason.isAllowedFor(party)) {
            throw new IllegalArgumentException(
                    "Party " + party + " cannot cancel with reason " + reason);
        }
        this.status = RideStatus.CANCELLED;
        this.cancellationReason = reason;
        this.cancellationFee = fee == null ? Money.ZERO : fee;
        this.timeline.add(new TimelineEntry(at, RideStatus.CANCELLED,
                "Cancelled by " + party + " (" + reason + "), fee: " + this.cancellationFee));
    }

    public String timelineAsText() {
        StringBuilder sb = new StringBuilder();
        sb.append("Timeline for ").append(id).append(":\n");
        for (TimelineEntry entry : timeline) {
            sb.append("  ").append(entry).append('\n');
        }
        return sb.toString().trim();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Ride other)) {
            return false;
        }
        return this.id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }

    @Override
    public String toString() {
        return id + " [" + status + "] " + request.getPickup().getName()
                + " -> " + currentPlannedDrop.getName();
    }
}
