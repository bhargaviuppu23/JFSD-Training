package com.ridehailing.model.user;

import com.ridehailing.exception.CaptainBusyException;
import com.ridehailing.exception.CaptainNotEligibleException;
import com.ridehailing.model.common.Location;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.vehicle.Vehicle;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Captain (driver) entity holding a final Vehicle reference (composition),
 * operational status, preferred trip distance, dues owed, and acceptance metrics.
 */
public class Captain extends User {

    public static final double DEFAULT_MAX_PREFERRED_TRIP_KM = 60.0;
    public static final Money CASH_DUES_LIMIT = Money.of(500);

    private static int idCounter = 2001;

    private final Vehicle vehicle;
    private CaptainStatus status;
    private final double maxPreferredTripKm;
    private Money duesOwed;
    private LocalDateTime lastDropTime;
    private String currentRideId;
    private int offersReceived;
    private int offersAccepted;

    /**
     * Simple constructor using default max preferred trip length (60 km).
     */
    public Captain(String name, String phone, Location location, Vehicle vehicle) {
        this(name, phone, location, vehicle, DEFAULT_MAX_PREFERRED_TRIP_KM);
    }

    /**
     * Constructor with custom preferred maximum trip distance.
     */
    public Captain(String name, String phone, Location location, Vehicle vehicle, double maxPreferredTripKm) {
        this(name, phone, location, vehicle, maxPreferredTripKm, 0, 0, Money.ZERO);
    }

    /**
     * Constructor for an existing captain bringing past ratings and opening cash dues.
     */
    public Captain(String name, String phone, Location location, Vehicle vehicle,
                   double maxPreferredTripKm, int pastRatingCount, int pastRatingTotal, Money openingDues) {
        super(nextId(), name, phone, location, pastRatingCount, pastRatingTotal);
        if (vehicle == null) {
            throw new IllegalArgumentException("Captain must have a Vehicle (composition)");
        }
        if (maxPreferredTripKm <= 0 || Double.isNaN(maxPreferredTripKm)) {
            throw new IllegalArgumentException("Max preferred trip km must be positive: " + maxPreferredTripKm);
        }
        if (openingDues == null) {
            throw new IllegalArgumentException("Opening dues cannot be null");
        }
        this.vehicle = vehicle;
        this.maxPreferredTripKm = maxPreferredTripKm;
        this.duesOwed = openingDues;
        this.status = CaptainStatus.KYC_PENDING;
    }

    private static String nextId() {
        return "CAP-" + (idCounter++);
    }

    @Override
    public String getRole() {
        return "Captain";
    }

    public Vehicle getVehicle() {
        return vehicle;
    }

    public CaptainStatus getStatus() {
        return status;
    }

    public double getMaxPreferredTripKm() {
        return maxPreferredTripKm;
    }

    public Money getDuesOwed() {
        return duesOwed;
    }

    public LocalDateTime getLastDropTime() {
        return lastDropTime;
    }

    public String getCurrentRideId() {
        return currentRideId;
    }

    public int getOffersReceived() {
        return offersReceived;
    }

    public int getOffersAccepted() {
        return offersAccepted;
    }

    public void verifyKyc() {
        if (this.status != CaptainStatus.KYC_PENDING) {
            throw new IllegalStateException("KYC can only be verified when KYC_PENDING; current: " + status);
        }
        this.status = CaptainStatus.OFFLINE;
    }

    public void goOnline(Location at, LocalDateTime time) throws CaptainNotEligibleException {
        Objects.requireNonNull(at, "Location cannot be null");
        Objects.requireNonNull(time, "Time cannot be null");
        if (this.status != CaptainStatus.OFFLINE) {
            throw new CaptainNotEligibleException(
                    getId() + " cannot go online from status " + status);
        }
        moveTo(at);
        this.status = CaptainStatus.AVAILABLE;
    }

    public void goOffline() throws CaptainBusyException {
        if (this.status == CaptainStatus.ON_RIDE) {
            throw new CaptainBusyException(getId() + " cannot go offline while ON_RIDE (" + currentRideId + ")");
        }
        this.status = CaptainStatus.OFFLINE;
    }

    public void recordOfferReceived() {
        this.offersReceived++;
    }

    public void acceptRide(String rideId, LocalDateTime time) throws CaptainBusyException {
        Objects.requireNonNull(rideId, "Ride ID cannot be null");
        Objects.requireNonNull(time, "Time cannot be null");
        if (this.status != CaptainStatus.AVAILABLE) {
            throw new CaptainBusyException(
                    getId() + " cannot accept ride " + rideId + " while status is " + status);
        }
        this.status = CaptainStatus.ON_RIDE;
        this.currentRideId = rideId;
        this.offersAccepted++;
    }

    public void reachPickup(Location pickup) {
        Objects.requireNonNull(pickup, "Pickup location cannot be null");
        if (this.status != CaptainStatus.ON_RIDE) {
            throw new IllegalStateException("reachPickup() requires ON_RIDE; current: " + status);
        }
        moveTo(pickup);
    }

    public void finishRide(Location drop, LocalDateTime time) {
        Objects.requireNonNull(drop, "Drop location cannot be null");
        Objects.requireNonNull(time, "Finish time cannot be null");
        if (this.status != CaptainStatus.ON_RIDE) {
            throw new IllegalStateException("finishRide() requires ON_RIDE; current: " + status);
        }
        moveTo(drop);
        this.lastDropTime = time;
        this.currentRideId = null;
        this.status = CaptainStatus.AVAILABLE;
    }

    public void releaseCancelledRide(Location currentAt) {
        Objects.requireNonNull(currentAt, "Location cannot be null");
        if (this.status != CaptainStatus.ON_RIDE) {
            throw new IllegalStateException("releaseCancelledRide() requires ON_RIDE; current: " + status);
        }
        moveTo(currentAt);
        this.currentRideId = null;
        this.status = CaptainStatus.AVAILABLE;
    }

    public void addDues(Money amount) {
        Objects.requireNonNull(amount, "Dues amount cannot be null");
        this.duesOwed = this.duesOwed.plus(amount);
    }

    public Money settleDues() {
        Money settled = this.duesOwed;
        this.duesOwed = Money.ZERO;
        return settled;
    }

    public void settleDues(Money amount) {
        Objects.requireNonNull(amount, "Settlement amount cannot be null");
        this.duesOwed = this.duesOwed.minus(amount);
    }

    public boolean isBlockedForCash() {
        return duesOwed.isGreaterThan(CASH_DUES_LIMIT);
    }

    public boolean isFlagged() {
        return getRatingCount() >= 5 && getAverageRating() < 4.0;
    }

    public double getAcceptanceRate() {
        if (offersReceived == 0) {
            return 0.0;
        }
        return (offersAccepted * 100.0) / offersReceived;
    }
}
