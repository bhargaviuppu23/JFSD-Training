package com.ridehailing.service;

import com.ridehailing.exception.InvalidRideStatusException;
import com.ridehailing.model.ride.Ride;
import com.ridehailing.model.ride.RideStatus;
import com.ridehailing.model.user.Captain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Handles mutual ride ratings, explicit-Comparator captain leaderboard,
 * and flagged captain reporting.
 */
public class RatingService {

    private final Set<String> customerRatedCaptainForRide = new HashSet<>();
    private final Set<String> captainRatedCustomerForRide = new HashSet<>();

    /**
     * Explicit Comparator: average rating high-to-low, then rating count high-to-low, then ID.
     */
    public static final Comparator<Captain> LEADERBOARD_COMPARATOR = new Comparator<Captain>() {
        @Override
        public int compare(Captain c1, Captain c2) {
            int avgCompare = Double.compare(c2.getAverageRating(), c1.getAverageRating());
            if (avgCompare != 0) {
                return avgCompare;
            }
            int countCompare = Integer.compare(c2.getRatingCount(), c1.getRatingCount());
            if (countCompare != 0) {
                return countCompare;
            }
            return c1.getId().compareTo(c2.getId());
        }
    };

    public void rateCaptain(Ride ride, int stars) throws InvalidRideStatusException {
        Objects.requireNonNull(ride, "Ride cannot be null");
        if (ride.getStatus() != RideStatus.COMPLETED) {
            throw new InvalidRideStatusException(
                    "Only COMPLETED rides can be rated; ride " + ride.getId() + " is " + ride.getStatus());
        }
        if (customerRatedCaptainForRide.contains(ride.getId())) {
            throw new InvalidRideStatusException(
                    "Customer has already rated captain for ride " + ride.getId());
        }
        ride.getCaptain().receiveRating(stars);
        customerRatedCaptainForRide.add(ride.getId());
    }

    public void rateCustomer(Ride ride, int stars) throws InvalidRideStatusException {
        Objects.requireNonNull(ride, "Ride cannot be null");
        if (ride.getStatus() != RideStatus.COMPLETED) {
            throw new InvalidRideStatusException(
                    "Only COMPLETED rides can be rated; ride " + ride.getId() + " is " + ride.getStatus());
        }
        if (captainRatedCustomerForRide.contains(ride.getId())) {
            throw new InvalidRideStatusException(
                    "Captain has already rated customer for ride " + ride.getId());
        }
        ride.getRequest().getCustomer().receiveRating(stars);
        captainRatedCustomerForRide.add(ride.getId());
    }

    public List<Captain> leaderboard(List<Captain> captains) {
        Objects.requireNonNull(captains, "Captains list cannot be null");
        List<Captain> sorted = new ArrayList<>(captains);
        sorted.sort(LEADERBOARD_COMPARATOR);
        return sorted;
    }

    public List<Captain> flaggedCaptains(List<Captain> captains) {
        Objects.requireNonNull(captains, "Captains list cannot be null");
        List<Captain> flagged = new ArrayList<>();
        for (Captain captain : captains) {
            if (captain.isFlagged()) {
                flagged.add(captain);
            }
        }
        return flagged;
    }
}
