package com.ridehailing.model.vehicle;

import com.ridehailing.model.common.Money;

public final class Auto extends Vehicle {

    private static final Money BASE_FARE = Money.of(25);
    private static final Money PER_KM_RATE = Money.of(11);
    private static final Money PER_MINUTE_RATE = Money.of(1);
    private static final Money MINIMUM_FARE = Money.of(35);

    public Auto(String registrationNumber, String model) {
        super(registrationNumber, model);
    }

    public Auto(String registrationNumber, String model, String colour) {
        super(registrationNumber, model, colour);
    }

    @Override
    public VehicleType getType() {
        return VehicleType.AUTO;
    }

    @Override
    public Money baseFare() {
        return BASE_FARE;
    }

    @Override
    public Money perKmRate() {
        return PER_KM_RATE;
    }

    @Override
    public Money perMinuteRate() {
        return PER_MINUTE_RATE;
    }

    @Override
    public Money minimumFare() {
        return MINIMUM_FARE;
    }

    @Override
    public int seatCapacity() {
        return 3;
    }

    @Override
    public double averageSpeedKmph() {
        return 30.0;
    }

    @Override
    public double peakSpeedKmph() {
        return 22.0;
    }
}
