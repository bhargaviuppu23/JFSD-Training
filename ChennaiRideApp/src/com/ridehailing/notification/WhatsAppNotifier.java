package com.ridehailing.notification;

import com.ridehailing.model.user.User;

import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/**
 * Bonus Open/Closed Principle demonstration: WhatsApp channel added without changing RideService.
 */
public class WhatsAppNotifier implements Notifier {

    private static final Set<RideEvent> WHATSAPP_EVENTS = EnumSet.of(
            RideEvent.CAPTAIN_ASSIGNED,
            RideEvent.RIDE_STARTED,
            RideEvent.RIDE_COMPLETED,
            RideEvent.PAYMENT_FAILED,
            RideEvent.RIDE_CANCELLED
    );

    private final NotificationLog log;

    public WhatsAppNotifier(NotificationLog log) {
        this.log = Objects.requireNonNull(log, "NotificationLog cannot be null");
    }

    @Override
    public boolean handles(RideEvent event) {
        Objects.requireNonNull(event, "RideEvent cannot be null");
        return WHATSAPP_EVENTS.contains(event);
    }

    @Override
    public void notify(User recipient, RideEvent event, String message) {
        if (handles(event)) {
            log.record(recipient, "WHATSAPP", event, message);
        }
    }
}
