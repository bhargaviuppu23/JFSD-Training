package com.ridehailing.notification;

/**
 * Events emitted across the ride and payment lifecycle.
 */
public enum RideEvent {
    RIDE_BOOKED,
    CAPTAIN_ASSIGNED,
    CAPTAIN_ARRIVED,
    RIDE_STARTED,
    DESTINATION_CHANGED,
    RIDE_COMPLETED,
    PAYMENT_SUCCESS,
    PAYMENT_FAILED,
    RIDE_CANCELLED
}
