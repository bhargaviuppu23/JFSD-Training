package com.ridehailing.notification;

import com.ridehailing.model.user.User;

import java.util.Objects;

/**
 * Push notification channel that handles every ride event.
 */
public class PushNotifier implements Notifier {

    private final NotificationLog log;

    public PushNotifier(NotificationLog log) {
        this.log = Objects.requireNonNull(log, "NotificationLog cannot be null");
    }

    @Override
    public void notify(User recipient, RideEvent event, String message) {
        log.record(recipient, "PUSH", event, message);
    }
}
