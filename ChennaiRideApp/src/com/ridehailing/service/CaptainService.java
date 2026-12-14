package com.ridehailing.service;

import com.ridehailing.exception.CaptainBusyException;
import com.ridehailing.exception.CaptainNotEligibleException;
import com.ridehailing.model.common.Location;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.user.Captain;
import com.ridehailing.model.vehicle.Vehicle;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Registry and lifecycle management service for Captains.
 */
public class CaptainService {

    private final Map<String, Captain> captainsById = new LinkedHashMap<>();

    public Captain registerCaptain(String name, String phone, Location location, Vehicle vehicle) {
        Captain captain = new Captain(name, phone, location, vehicle);
        captainsById.put(captain.getId(), captain);
        return captain;
    }

    public Captain registerCaptain(String name, String phone, Location location,
                                   Vehicle vehicle, double maxPreferredTripKm) {
        Captain captain = new Captain(name, phone, location, vehicle, maxPreferredTripKm);
        captainsById.put(captain.getId(), captain);
        return captain;
    }

    public Captain registerExistingCaptain(String name, String phone, Location location, Vehicle vehicle,
                                           double maxPreferredTripKm, int ratingCount, int ratingTotal,
                                           Money openingDues) {
        Captain captain = new Captain(name, phone, location, vehicle,
                maxPreferredTripKm, ratingCount, ratingTotal, openingDues);
        captainsById.put(captain.getId(), captain);
        return captain;
    }

    public void addCaptain(Captain captain) {
        Objects.requireNonNull(captain, "Captain cannot be null");
        captainsById.put(captain.getId(), captain);
    }

    public void verifyKyc(Captain captain) {
        Objects.requireNonNull(captain, "Captain cannot be null");
        captain.verifyKyc();
    }

    public void goOnline(Captain captain, Location at, LocalDateTime time)
            throws CaptainNotEligibleException {
        Objects.requireNonNull(captain, "Captain cannot be null");
        captain.goOnline(at, time);
    }

    public void goOffline(Captain captain) throws CaptainBusyException {
        Objects.requireNonNull(captain, "Captain cannot be null");
        captain.goOffline();
    }

    public Captain findById(String captainId) {
        return captainsById.get(captainId);
    }

    public List<Captain> getAllCaptains() {
        return Collections.unmodifiableList(new ArrayList<>(captainsById.values()));
    }
}
