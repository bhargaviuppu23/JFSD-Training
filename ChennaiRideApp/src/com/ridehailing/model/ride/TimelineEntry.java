package com.ridehailing.model.ride;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Objects;

/**
 * Immutable timeline event recorded during a ride's lifecycle.
 */
public final class TimelineEntry {

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final LocalDateTime time;
    private final RideStatus status;
    private final String note;

    public TimelineEntry(LocalDateTime time, RideStatus status, String note) {
        this.time = Objects.requireNonNull(time, "Time cannot be null");
        this.status = Objects.requireNonNull(status, "Status cannot be null");
        this.note = Objects.requireNonNull(note, "Note cannot be null");
    }

    public LocalDateTime getTime() {
        return time;
    }

    public RideStatus getStatus() {
        return status;
    }

    public String getNote() {
        return note;
    }

    @Override
    public String toString() {
        return "[" + time.format(FORMATTER) + "] " + status + " - " + note;
    }
}
