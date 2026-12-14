package com.ridehailing.notification;

import com.ridehailing.model.user.User;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * In-memory audit log of all notifications dispatched to users.
 */
public class NotificationLog {

    public static final class Entry {
        private final String userId;
        private final String userName;
        private final String channel;
        private final RideEvent event;
        private final String message;

        public Entry(String userId, String userName, String channel, RideEvent event, String message) {
            this.userId = userId;
            this.userName = userName;
            this.channel = channel;
            this.event = event;
            this.message = message;
        }

        public String getUserId() {
            return userId;
        }

        public String getUserName() {
            return userName;
        }

        public String getChannel() {
            return channel;
        }

        public RideEvent getEvent() {
            return event;
        }

        public String getMessage() {
            return message;
        }

        @Override
        public String toString() {
            return "[" + channel + "] -> " + userId + " (" + userName + ") [" + event + "]: " + message;
        }
    }

    private final List<Entry> entries = new ArrayList<>();

    public void record(User recipient, String channel, RideEvent event, String message) {
        Objects.requireNonNull(recipient, "Recipient cannot be null");
        Objects.requireNonNull(channel, "Channel cannot be null");
        Objects.requireNonNull(event, "Event cannot be null");
        Objects.requireNonNull(message, "Message cannot be null");
        entries.add(new Entry(recipient.getId(), recipient.getName(), channel, event, message));
    }

    public List<Entry> getAllEntries() {
        return Collections.unmodifiableList(entries);
    }

    public List<Entry> getEntriesForUser(User user) {
        Objects.requireNonNull(user, "User cannot be null");
        List<Entry> result = new ArrayList<>();
        for (Entry entry : entries) {
            if (entry.getUserId().equals(user.getId())) {
                result.add(entry);
            }
        }
        return Collections.unmodifiableList(result);
    }

    public void printForUser(User user) {
        List<Entry> userEntries = getEntriesForUser(user);
        System.out.println("Notifications for " + user.getId() + " (" + user.getName() + "):");
        if (userEntries.isEmpty()) {
            System.out.println("  (none)");
            return;
        }
        for (Entry entry : userEntries) {
            System.out.println("  " + entry);
        }
    }
}
