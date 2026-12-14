package com.ridehailing.model.ride;

import com.ridehailing.model.common.Money;
import com.ridehailing.model.vehicle.VehicleType;

import java.util.Locale;
import java.util.Objects;

/**
 * Immutable pre-booking fare estimate for a given vehicle type.
 */
public final class FareEstimate {

    private final VehicleType vehicleType;
    private final double distanceKm;
    private final long estimatedMinutes;
    private final double surgeMultiplier;
    private final Money fareBeforeSurge;
    private final Money surgeCharge;
    private final Money nightCharge;
    private final Money subtotal;
    private final Money gst;
    private final Money total;

    public FareEstimate(VehicleType vehicleType, double distanceKm, long estimatedMinutes,
                        double surgeMultiplier, Money fareBeforeSurge, Money surgeCharge,
                        Money nightCharge) {
        this.vehicleType = Objects.requireNonNull(vehicleType);
        this.distanceKm = distanceKm;
        this.estimatedMinutes = estimatedMinutes;
        this.surgeMultiplier = surgeMultiplier;
        this.fareBeforeSurge = Objects.requireNonNull(fareBeforeSurge);
        this.surgeCharge = Objects.requireNonNull(surgeCharge);
        this.nightCharge = Objects.requireNonNull(nightCharge);
        this.subtotal = fareBeforeSurge.plus(surgeCharge).plus(nightCharge);
        this.gst = subtotal.percent(5);
        this.total = subtotal.plus(gst);
    }

    public VehicleType getVehicleType() {
        return vehicleType;
    }

    public double getDistanceKm() {
        return distanceKm;
    }

    public long getEstimatedMinutes() {
        return estimatedMinutes;
    }

    public double getSurgeMultiplier() {
        return surgeMultiplier;
    }

    public Money getFareBeforeSurge() {
        return fareBeforeSurge;
    }

    public Money getSurgeCharge() {
        return surgeCharge;
    }

    public Money getNightCharge() {
        return nightCharge;
    }

    public Money getSubtotal() {
        return subtotal;
    }

    public Money getGst() {
        return gst;
    }

    public Money getTotal() {
        return total;
    }

    @Override
    public String toString() {
        return String.format(Locale.US,
                "%-12s | %5.2f km | %2d min | Surge %.1fx | Base %s | GST %s | Est. Total %s",
                vehicleType.getDisplayName(), distanceKm, estimatedMinutes, surgeMultiplier,
                fareBeforeSurge, gst, total);
    }
}
