package com.ridehailing.model.ride;

import com.ridehailing.model.common.Money;
import com.ridehailing.model.vehicle.VehicleType;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Immutable itemised fare receipt that calculates its own tripFare, subtotal,
 * GST (5%), and total strictly from its line items so the numbers can never disagree.
 */
public final class FareReceipt {

    private final String rideId;
    private final VehicleType vehicleType;
    private final double actualDistanceKm;
    private final long actualMinutes;
    private final long waitingMinutes;
    private final double surgeMultiplier;
    private final boolean nightChargeApplied;
    private final String couponCode;

    private final Money fareBeforeSurge;
    private final Money waitingCharge;
    private final Money surgeCharge;
    private final Money nightCharge;
    private final Money tripFare;
    private final Money couponDiscount;
    private final Money previousFees;
    private final List<OutstandingFee> previousFeeItems;
    private final Money subtotal;
    private final Money gst;
    private final Money total;

    public FareReceipt(String rideId, VehicleType vehicleType,
                       double actualDistanceKm, long actualMinutes, long waitingMinutes,
                       double surgeMultiplier, boolean nightChargeApplied, String couponCode,
                       Money fareBeforeSurge, Money waitingCharge, Money surgeCharge,
                       Money nightCharge, Money couponDiscount,
                       List<OutstandingFee> previousFeeItems) {
        this.rideId = Objects.requireNonNull(rideId, "Ride ID cannot be null");
        this.vehicleType = Objects.requireNonNull(vehicleType, "VehicleType cannot be null");
        this.actualDistanceKm = actualDistanceKm;
        this.actualMinutes = actualMinutes;
        this.waitingMinutes = waitingMinutes;
        this.surgeMultiplier = surgeMultiplier;
        this.nightChargeApplied = nightChargeApplied;
        this.couponCode = couponCode;

        this.fareBeforeSurge = Objects.requireNonNull(fareBeforeSurge);
        this.waitingCharge = Objects.requireNonNull(waitingCharge);
        this.surgeCharge = Objects.requireNonNull(surgeCharge);
        this.nightCharge = Objects.requireNonNull(nightCharge);
        this.couponDiscount = Objects.requireNonNull(couponDiscount);
        this.previousFeeItems = previousFeeItems == null ? List.of() : List.copyOf(previousFeeItems);

        Money prevSum = Money.ZERO;
        for (OutstandingFee fee : this.previousFeeItems) {
            prevSum = prevSum.plus(fee.getAmount());
        }
        this.previousFees = prevSum;

        this.tripFare = this.fareBeforeSurge
                .plus(this.waitingCharge)
                .plus(this.surgeCharge)
                .plus(this.nightCharge);
        this.subtotal = this.tripFare
                .minus(this.couponDiscount)
                .plus(this.previousFees);
        this.gst = this.subtotal.percent(5);
        this.total = this.subtotal.plus(this.gst);
    }

    public String getRideId() {
        return rideId;
    }

    public VehicleType getVehicleType() {
        return vehicleType;
    }

    public double getActualDistanceKm() {
        return actualDistanceKm;
    }

    public long getActualMinutes() {
        return actualMinutes;
    }

    public long getWaitingMinutes() {
        return waitingMinutes;
    }

    public double getSurgeMultiplier() {
        return surgeMultiplier;
    }

    public boolean isNightChargeApplied() {
        return nightChargeApplied;
    }

    public String getCouponCode() {
        return couponCode;
    }

    public Money getFareBeforeSurge() {
        return fareBeforeSurge;
    }

    public Money getWaitingCharge() {
        return waitingCharge;
    }

    public Money getSurgeCharge() {
        return surgeCharge;
    }

    public Money getNightCharge() {
        return nightCharge;
    }

    public Money getTripFare() {
        return tripFare;
    }

    public Money getCouponDiscount() {
        return couponDiscount;
    }

    public Money getPreviousFees() {
        return previousFees;
    }

    public List<OutstandingFee> getPreviousFeeItems() {
        return previousFeeItems;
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

    public String formatAsText() {
        StringBuilder sb = new StringBuilder();
        sb.append("----- FARE RECEIPT (").append(rideId).append(" | ")
          .append(vehicleType.getDisplayName()).append(") -----\n");
        sb.append(String.format(Locale.US, "  Distance / Time      : %.2f km, %d min%n",
                actualDistanceKm, actualMinutes));
        sb.append(String.format(Locale.US, "  Fare before surge    : %s%n", fareBeforeSurge));
        if (waitingCharge.isGreaterThan(Money.ZERO)) {
            sb.append(String.format(Locale.US, "  Waiting (%d min)      : %s%n", waitingMinutes, waitingCharge));
        }
        if (surgeCharge.isGreaterThan(Money.ZERO)) {
            sb.append(String.format(Locale.US, "  Surge (%.1fx)         : %s%n", surgeMultiplier, surgeCharge));
        }
        if (nightChargeApplied && nightCharge.isGreaterThan(Money.ZERO)) {
            sb.append(String.format(Locale.US, "  Night charge (20%%)   : %s%n", nightCharge));
        }
        sb.append(String.format(Locale.US, "  Trip fare            : %s%n", tripFare));
        if (couponDiscount.isGreaterThan(Money.ZERO)) {
            sb.append(String.format(Locale.US, "  Coupon (%-9s)   : -%s%n", couponCode, couponDiscount));
        }
        if (previousFees.isGreaterThan(Money.ZERO)) {
            sb.append(String.format(Locale.US, "  Previous fees        : %s%n", previousFees));
        }
        sb.append(String.format(Locale.US, "  Subtotal             : %s%n", subtotal));
        sb.append(String.format(Locale.US, "  GST (5%%)             : %s%n", gst));
        sb.append(String.format(Locale.US, "  TOTAL                : %s%n", total));
        sb.append("----------------------------------------------");
        return sb.toString();
    }

    @Override
    public String toString() {
        return formatAsText();
    }
}
