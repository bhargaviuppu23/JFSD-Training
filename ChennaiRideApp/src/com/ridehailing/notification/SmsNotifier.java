package com.ridehailing.notification;

import com.ridehailing.model.user.User;

import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/**
 * SMS notification channel that sends only critical ride and payment events.
 */
public class SmsNotifier implements Notifier {

    private static final Set<RideEvent> IMPORTANT_EVENTS = EnumSet.of(
            RideEvent.CAPTAIN_ASSIGNED,
            RideEvent.RIDE_COMPLETED,
            RideEvent.PAYMENT_SUCCESS,
            RideEvent.PAYMENT_FAILED,
            RideEvent.RIDE_CANCELLED
    );

    private final NotificationLog log;

    public SmsNotifier(NotificationLog log) {
        this.log = Objects.requireNonNull(log, "NotificationLog cannot be null");
    }

    @Override
    public boolean handles(RideEvent event) {
        Objects.requireNonNull(event, "RideEvent cannot be null");
        return IMPORTANT_EVENTS.contains(event);
    }

    @Override
    public void notify(User recipient, RideEvent event, String message) {
        if (handles(event)) {
            log.record(recipient, "SMS", event, message);
        }
    }
}
