package com.ridehailing.model.common;

import com.ridehailing.exception.OutOfServiceAreaException;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Objects;

/**
 * Defines Chennai Metro boundaries, hotspots, congested zones, peak hours, and night hours.
 */
public final class ServiceArea {

    public static final double MIN_LATITUDE = 12.80;
    public static final double MAX_LATITUDE = 13.20;
    public static final double MIN_LONGITUDE = 80.00;
    public static final double MAX_LONGITUDE = 80.32;

    public static final double HOTSPOT_RADIUS_KM = 1.5;
    public static final double CONGESTED_RADIUS_KM = 3.0;

    private static final List<Location> HOTSPOTS = List.of(
            ChennaiPlaces.CHENNAI_CENTRAL,
            ChennaiPlaces.KOYAMBEDU,
            ChennaiPlaces.CHENNAI_AIRPORT
    );

    private static final List<Location> CONGESTED_ZONES = List.of(
            ChennaiPlaces.T_NAGAR,
            ChennaiPlaces.KOYAMBEDU,
            ChennaiPlaces.PERUNGUDI,
            ChennaiPlaces.SHOLINGANALLUR
    );

    private ServiceArea() {
        // Static service-area rules
    }

    public static boolean isInside(Location location) {
        Objects.requireNonNull(location, "Location cannot be null");
        double lat = location.getLatitude();
        double lon = location.getLongitude();
        return lat >= MIN_LATITUDE && lat <= MAX_LATITUDE
                && lon >= MIN_LONGITUDE && lon <= MAX_LONGITUDE;
    }

    public static void validateTripPoints(Location pickup, Location drop) throws OutOfServiceAreaException {
        Objects.requireNonNull(pickup, "Pickup location cannot be null");
        Objects.requireNonNull(drop, "Drop location cannot be null");
        if (!isInside(pickup)) {
            throw new OutOfServiceAreaException(
                    "Pickup location is outside Chennai Metro service area: " + pickup);
        }
        if (!isInside(drop)) {
            throw new OutOfServiceAreaException(
                    "Drop location is outside Chennai Metro service area: " + drop);
        }
    }

    public static boolean isHotspot(Location location) {
        Objects.requireNonNull(location, "Location cannot be null");
        for (Location hotspot : HOTSPOTS) {
            if (location.isWithinKm(hotspot, HOTSPOT_RADIUS_KM)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isCongestedZone(Location location) {
        Objects.requireNonNull(location, "Location cannot be null");
        for (Location zone : CONGESTED_ZONES) {
            if (location.isWithinKm(zone, CONGESTED_RADIUS_KM)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isPeakHour(LocalDateTime time) {
        Objects.requireNonNull(time, "Time cannot be null");
        LocalTime t = time.toLocalTime();
        boolean morningPeak = !t.isBefore(LocalTime.of(8, 0)) && t.isBefore(LocalTime.of(11, 0));
        boolean eveningPeak = !t.isBefore(LocalTime.of(17, 0)) && t.isBefore(LocalTime.of(21, 0));
        return morningPeak || eveningPeak;
    }

    public static boolean isNightHour(LocalDateTime time) {
        Objects.requireNonNull(time, "Time cannot be null");
        LocalTime t = time.toLocalTime();
        return !t.isBefore(LocalTime.of(23, 0)) || t.isBefore(LocalTime.of(5, 0));
    }
}
