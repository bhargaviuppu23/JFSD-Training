package com.ridehailing.notification;

import com.ridehailing.model.user.User;

import java.util.Objects;

/**
 * Contract for sending ride notifications without RideService knowing concrete channels.
 */
public interface Notifier {

    void notify(User recipient, RideEvent event, String message);

    default boolean handles(RideEvent event) {
        Objects.requireNonNull(event, "RideEvent cannot be null");
        return true;
    }
}
