package com.ridehailing.model.vehicle;

import com.ridehailing.model.common.Money;

public final class Bike extends Vehicle {

    private static final Money BASE_FARE = Money.of(15);
    private static final Money PER_KM_RATE = Money.of(5);
    private static final Money PER_MINUTE_RATE = Money.of("0.50");
    private static final Money MINIMUM_FARE = Money.of(25);

    public Bike(String registrationNumber, String model) {
        super(registrationNumber, model);
    }

    public Bike(String registrationNumber, String model, String colour) {
        super(registrationNumber, model, colour);
    }

    @Override
    public VehicleType getType() {
        return VehicleType.BIKE;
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
        return 1;
    }

    @Override
    public double averageSpeedKmph() {
        return 35.0;
    }

    @Override
    public double peakSpeedKmph() {
        return 28.0;
    }
}
