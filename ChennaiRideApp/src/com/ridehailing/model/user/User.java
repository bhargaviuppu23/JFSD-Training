package com.ridehailing.model.user;

import com.ridehailing.model.common.Location;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Abstract base class for all platform users (Customers and Captains).
 */
public abstract class User {

    private static final Pattern INDIAN_PHONE_PATTERN = Pattern.compile("^\\+91 \\d{5} \\d{5}$");

    private final String id;
    private final String name;
    private final String phone;
    private Location location;
    private int ratingCount;
    private int ratingTotal;

    protected User(String id, String name, String phone, Location location) {
        this(id, name, phone, location, 0, 0);
    }

    protected User(String id, String name, String phone, Location location, int ratingCount, int ratingTotal) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("User ID cannot be null or blank");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("User name cannot be null or blank");
        }
        if (phone == null || !INDIAN_PHONE_PATTERN.matcher(phone.trim()).matches()) {
            throw new IllegalArgumentException(
                    "Phone must match +91 XXXXX XXXXX format: " + phone);
        }
        if (location == null) {
            throw new IllegalArgumentException("User location cannot be null");
        }
        if (ratingCount < 0 || ratingTotal < 0) {
            throw new IllegalArgumentException("Ratings cannot be negative");
        }
        this.id = id.trim();
        this.name = name.trim();
        this.phone = phone.trim();
        this.location = location;
        this.ratingCount = ratingCount;
        this.ratingTotal = ratingTotal;
    }

    public abstract String getRole();

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getPhone() {
        return phone;
    }

    public Location getLocation() {
        return location;
    }

    protected final void moveTo(Location newLocation) {
        if (newLocation == null) {
            throw new IllegalArgumentException("New location cannot be null");
        }
        this.location = newLocation;
    }

    public void receiveRating(int stars) {
        if (stars < 1 || stars > 5) {
            throw new IllegalArgumentException("Rating stars must be between 1 and 5: " + stars);
        }
        this.ratingCount++;
        this.ratingTotal += stars;
    }

    public double getAverageRating() {
        return ratingCount == 0 ? 0.0 : (double) ratingTotal / ratingCount;
    }

    public int getRatingCount() {
        return ratingCount;
    }

    public int getRatingTotal() {
        return ratingTotal;
    }

    @Override
    public final boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof User other)) {
            return false;
        }
        return this.id.equals(other.id);
    }

    @Override
    public final int hashCode() {
        return Objects.hash(id);
    }

    @Override
    public String toString() {
        return getRole() + "{" + id + ", " + name + ", rating="
                + String.format(java.util.Locale.US, "%.2f", getAverageRating())
                + " (" + ratingCount + ")}";
    }
}
