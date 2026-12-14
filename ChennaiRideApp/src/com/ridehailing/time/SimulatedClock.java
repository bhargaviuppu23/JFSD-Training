package com.ridehailing.time;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Objects;

/**
 * Deterministic simulated clock used instead of the system clock so that
 * every simulated day produces identical timestamps and output.
 */
public final class SimulatedClock {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private LocalDateTime currentTime;

    public SimulatedClock(LocalDateTime initialTime) {
        this.currentTime = Objects.requireNonNull(initialTime, "Initial time cannot be null");
    }

    public LocalDateTime now() {
        return currentTime;
    }

    public void advanceMinutes(long minutes) {
        if (minutes < 0) {
            throw new IllegalArgumentException("Minutes to advance cannot be negative: " + minutes);
        }
        this.currentTime = this.currentTime.plusMinutes(minutes);
    }

    public void advanceSeconds(long seconds) {
        if (seconds < 0) {
            throw new IllegalArgumentException("Seconds to advance cannot be negative: " + seconds);
        }
        this.currentTime = this.currentTime.plusSeconds(seconds);
    }

    public void advanceTo(LocalDateTime targetTime) {
        Objects.requireNonNull(targetTime, "Target time cannot be null");
        if (targetTime.isBefore(this.currentTime)) {
            throw new IllegalArgumentException(
                    "Simulated clock cannot move backwards from " + currentTime + " to " + targetTime);
        }
        this.currentTime = targetTime;
    }

    public String formattedNow() {
        return currentTime.format(TIME_FORMAT);
    }
}
