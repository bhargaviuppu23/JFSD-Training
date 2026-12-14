package com.ridehailing.service;

import com.ridehailing.model.common.Location;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.common.ServiceArea;
import com.ridehailing.model.ride.FareEstimate;
import com.ridehailing.model.ride.FareReceipt;
import com.ridehailing.model.ride.OutstandingFee;
import com.ridehailing.model.ride.Ride;
import com.ridehailing.model.vehicle.Auto;
import com.ridehailing.model.vehicle.Bike;
import com.ridehailing.model.vehicle.CabEconomy;
import com.ridehailing.model.vehicle.CabPremium;
import com.ridehailing.model.vehicle.Vehicle;
import com.ridehailing.model.vehicle.VehicleType;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Calculates surge multipliers, pre-booking estimates, and itemised final FareReceipts
 * using BigDecimal/Money arithmetic only.
 */
public class FareService {

    public static final int GST_PERCENT = 5;
    public static final int COMMISSION_PERCENT = 20;
    public static final int NIGHT_CHARGE_PERCENT = 20;
    public static final long FREE_WAITING_MINUTES = 3;
    public static final Money WAITING_FEE_PER_MINUTE = Money.of(1);
    public static final String COUPON_FIRSTRIDE = "FIRSTRIDE";
    public static final Money FIRSTRIDE_DISCOUNT = Money.of(50);
    public static final Money FIRSTRIDE_MIN_TRIP_FARE = Money.of(100);

    private static final Map<VehicleType, Vehicle> RATE_CARDS = Map.of(
            VehicleType.BIKE, new Bike("TN-00-AA-0001", "RateCardBike"),
            VehicleType.AUTO, new Auto("TN-00-AA-0002", "RateCardAuto"),
            VehicleType.CAB_ECONOMY, new CabEconomy("TN-00-AA-0003", "RateCardEconomy"),
            VehicleType.CAB_PREMIUM, new CabPremium("TN-00-AA-0004", "RateCardPremium")
    );

    public Vehicle getRateCardVehicle(VehicleType type) {
        Objects.requireNonNull(type, "VehicleType cannot be null");
        return RATE_CARDS.get(type);
    }

    public boolean isValidCoupon(String couponCode) {
        return COUPON_FIRSTRIDE.equalsIgnoreCase(couponCode);
    }

    /**
     * Computes surge multiplier according to assignment Section 3.3:
     * 1.0 base + 0.1 peak (+ 0.3 if pickup is hotspot) + supply/demand imbalance,
     * rounded to 1 decimal HALF_UP, capped at 2.0.
     */
    public double calculateSurge(Location pickup, LocalDateTime time,
                                 int openRequestsNearPickup, int freeCaptainsNearPickup) {
        Objects.requireNonNull(pickup, "Pickup cannot be null");
        Objects.requireNonNull(time, "Time cannot be null");
        if (openRequestsNearPickup < 0 || freeCaptainsNearPickup < 0) {
            throw new IllegalArgumentException("Demand and supply counts cannot be negative");
        }

        BigDecimal surge = BigDecimal.ONE;
        if (ServiceArea.isPeakHour(time)) {
            surge = surge.add(new BigDecimal("0.1"));
            if (ServiceArea.isHotspot(pickup)) {
                surge = surge.add(new BigDecimal("0.3"));
            }
        }

        int demand = openRequestsNearPickup + 1;
        int supply = freeCaptainsNearPickup;
        if (supply == 0) {
            surge = surge.add(new BigDecimal("0.5"));
        } else if (demand > supply) {
            BigDecimal imbalance = new BigDecimal("0.25")
                    .multiply(BigDecimal.valueOf(demand - supply))
                    .divide(BigDecimal.valueOf(supply), 6, RoundingMode.HALF_UP);
            surge = surge.add(imbalance);
        }

        surge = surge.setScale(1, RoundingMode.HALF_UP);
        BigDecimal cap = new BigDecimal("2.0");
        if (surge.compareTo(cap) > 0) {
            surge = cap;
        }
        return surge.doubleValue();
    }

    public FareEstimate estimateFare(VehicleType type, Location pickup, Location drop,
                                     double surgeMultiplier, LocalDateTime time) {
        Objects.requireNonNull(type, "VehicleType cannot be null");
        Objects.requireNonNull(pickup, "Pickup cannot be null");
        Objects.requireNonNull(drop, "Drop cannot be null");
        Objects.requireNonNull(time, "Time cannot be null");

        Vehicle vehicle = getRateCardVehicle(type);
        double km = pickup.distanceTo(drop);
        boolean peak = ServiceArea.isPeakHour(time);
        boolean congested = ServiceArea.isCongestedZone(pickup) || ServiceArea.isCongestedZone(drop);
        long minutes = vehicle.travelMinutes(km, peak, congested);

        Money fareBeforeSurge = vehicle.calculateBaseFare(km, minutes);
        Money surgeCharge = computeSurgeCharge(fareBeforeSurge, surgeMultiplier);
        Money nightCharge = ServiceArea.isNightHour(time)
                ? fareBeforeSurge.plus(surgeCharge).percent(NIGHT_CHARGE_PERCENT)
                : Money.ZERO;

        return new FareEstimate(type, km, minutes, surgeMultiplier,
                fareBeforeSurge, surgeCharge, nightCharge);
    }

    public FareReceipt buildReceipt(Ride ride, long actualMinutes, long waitingMinutes,
                                    List<OutstandingFee> previousFeeItems) {
        Objects.requireNonNull(ride, "Ride cannot be null");
        Vehicle vehicle = ride.getCaptain() != null
                ? ride.getCaptain().getVehicle()
                : getRateCardVehicle(ride.getRequest().getVehicleType());
        boolean nightTrip = ride.getStartedAt() != null && ServiceArea.isNightHour(ride.getStartedAt());
        return buildReceipt(
                ride.getId(),
                vehicle,
                ride.actualDistanceKm(),
                actualMinutes,
                waitingMinutes,
                ride.getSurgeMultiplier(),
                nightTrip,
                ride.getRequest().getCouponCode(),
                previousFeeItems
        );
    }

    public FareReceipt buildReceipt(String rideId, Vehicle vehicle, double actualDistanceKm,
                                    long actualMinutes, long waitingMinutes,
                                    double surgeMultiplier, boolean nightTrip,
                                    String couponCode, List<OutstandingFee> previousFeeItems) {
        Objects.requireNonNull(vehicle, "Vehicle cannot be null");

        Money fareBeforeSurge = vehicle.calculateBaseFare(actualDistanceKm, actualMinutes);

        long billableWaitingMinutes = Math.max(0L, waitingMinutes - FREE_WAITING_MINUTES);
        Money waitingCharge = WAITING_FEE_PER_MINUTE.times(billableWaitingMinutes);

        Money surgeCharge = computeSurgeCharge(fareBeforeSurge, surgeMultiplier);

        Money nightCharge = nightTrip
                ? fareBeforeSurge.plus(surgeCharge).percent(NIGHT_CHARGE_PERCENT)
                : Money.ZERO;

        Money tripFare = fareBeforeSurge
                .plus(waitingCharge)
                .plus(surgeCharge)
                .plus(nightCharge);

        Money couponDiscount = Money.ZERO;
        String appliedCoupon = null;
        if (couponCode != null && COUPON_FIRSTRIDE.equalsIgnoreCase(couponCode.trim())
                && !tripFare.isLessThan(FIRSTRIDE_MIN_TRIP_FARE)) {
            Money floored = tripFare.minus(FIRSTRIDE_DISCOUNT).max(vehicle.minimumFare());
            couponDiscount = tripFare.minus(floored);
            appliedCoupon = COUPON_FIRSTRIDE;
        }

        return new FareReceipt(
                rideId,
                vehicle.getType(),
                actualDistanceKm,
                actualMinutes,
                waitingMinutes,
                surgeMultiplier,
                nightTrip,
                appliedCoupon,
                fareBeforeSurge,
                waitingCharge,
                surgeCharge,
                nightCharge,
                couponDiscount,
                previousFeeItems
        );
    }

    private Money computeSurgeCharge(Money fareBeforeSurge, double surgeMultiplier) {
        if (surgeMultiplier <= 1.0) {
            return Money.ZERO;
        }
        BigDecimal factor = BigDecimal.valueOf(surgeMultiplier).subtract(BigDecimal.ONE);
        return fareBeforeSurge.times(factor);
    }
}
