package com.ridehailing.model.common;

import java.util.Locale;
import java.util.Objects;

/**
 * Immutable geographic point with a display label.
 * Value equality is determined strictly by coordinates (latitude and longitude).
 */
public final class Location {

    private static final double EARTH_RADIUS_KM = 6371.0;

    private final String name;
    private final double latitude;
    private final double longitude;

    public Location(String name, double latitude, double longitude) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Location name cannot be null or blank");
        }
        if (latitude < -90.0 || latitude > 90.0 || Double.isNaN(latitude)) {
            throw new IllegalArgumentException("Invalid latitude: " + latitude);
        }
        if (longitude < -180.0 || longitude > 180.0 || Double.isNaN(longitude)) {
            throw new IllegalArgumentException("Invalid longitude: " + longitude);
        }
        this.name = name.trim();
        this.latitude = latitude;
        this.longitude = longitude;
    }

    public String getName() {
        return name;
    }

    public double getLatitude() {
        return latitude;
    }

    public double getLongitude() {
        return longitude;
    }

    /**
     * Straight-line distance in kilometers using the Haversine formula.
     */
    public double distanceTo(Location other) {
        Objects.requireNonNull(other, "Destination location cannot be null");
        double dLat = Math.toRadians(other.latitude - this.latitude);
        double dLon = Math.toRadians(other.longitude - this.longitude);
        double lat1Rad = Math.toRadians(this.latitude);
        double lat2Rad = Math.toRadians(other.latitude);

        double a = Math.sin(dLat / 2.0) * Math.sin(dLat / 2.0)
                + Math.cos(lat1Rad) * Math.cos(lat2Rad)
                * Math.sin(dLon / 2.0) * Math.sin(dLon / 2.0);
        double c = 2.0 * Math.atan2(Math.sqrt(a), Math.sqrt(1.0 - a));
        return EARTH_RADIUS_KM * c;
    }

    public boolean isWithinKm(Location other, double km) {
        if (km < 0) {
            throw new IllegalArgumentException("Distance radius cannot be negative: " + km);
        }
        return distanceTo(other) <= km;
    }

    public boolean isWithinMeters(Location other, double meters) {
        if (meters < 0) {
            throw new IllegalArgumentException("Distance radius in meters cannot be negative: " + meters);
        }
        return distanceTo(other) * 1000.0 <= meters;
    }

    /**
     * Returns an intermediate point along the path towards {@code dest} at {@code fraction} in [0, 1].
     */
    public Location pointTowards(Location dest, double fraction, String newName) {
        Objects.requireNonNull(dest, "Destination location cannot be null");
        if (fraction < 0.0 || fraction > 1.0 || Double.isNaN(fraction)) {
            throw new IllegalArgumentException("Fraction must be between 0.0 and 1.0: " + fraction);
        }
        double lat = this.latitude + fraction * (dest.latitude - this.latitude);
        double lon = this.longitude + fraction * (dest.longitude - this.longitude);
        return new Location(newName, lat, lon);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Location other)) {
            return false;
        }
        return Double.compare(this.latitude, other.latitude) == 0
                && Double.compare(this.longitude, other.longitude) == 0;
    }

    @Override
    public int hashCode() {
        return Objects.hash(latitude, longitude);
    }

    @Override
    public String toString() {
        return String.format(Locale.US, "%s (%.4f, %.4f)", name, latitude, longitude);
    }
}
