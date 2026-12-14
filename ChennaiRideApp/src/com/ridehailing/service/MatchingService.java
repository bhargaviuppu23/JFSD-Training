package com.ridehailing.service;

import com.ridehailing.exception.InvalidRideStatusException;
import com.ridehailing.exception.NoCaptainAvailableException;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.common.ServiceArea;
import com.ridehailing.model.payment.PaymentMethod;
import com.ridehailing.model.ride.CancellationReason;
import com.ridehailing.model.ride.Ride;
import com.ridehailing.model.ride.RideRequest;
import com.ridehailing.model.user.Captain;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Evaluates all 6 captain eligibility rules and dispatches rides nearest-first
 * with up to 3 rejections before cancelling as NO_CAPTAIN_AVAILABLE.
 */
public class MatchingService {

    public static final double MATCH_RADIUS_KM = 7.5;
    public static final int MAX_REJECTIONS = 3;

    /**
     * Returns null if captain is eligible for the request, or a human-readable ineligibility reason.
     */
    public String ineligibilityReason(Captain captain, RideRequest request,
                                      Set<String> excludedCaptainIds, LocalDateTime now) {
        Objects.requireNonNull(captain, "Captain cannot be null");
        Objects.requireNonNull(request, "RideRequest cannot be null");
        Objects.requireNonNull(now, "Time cannot be null");

        if (!captain.getStatus().canReceiveOffers()) {
            return captain.getStatus().getLabel().toLowerCase(Locale.ROOT);
        }
        if (captain.getLastDropTime() != null && now.isBefore(captain.getLastDropTime())) {
            return "not free yet (last drop at " + captain.getLastDropTime().toLocalTime() + ")";
        }
        if (captain.getVehicle().getType() != request.getVehicleType()) {
            return "vehicle mismatch (" + captain.getVehicle().getType().getDisplayName() + ")";
        }
        double distanceKm = captain.getLocation().distanceTo(request.getPickup());
        if (distanceKm > MATCH_RADIUS_KM) {
            return String.format(Locale.US, "too far (%.1f km at %s)",
                    distanceKm, captain.getLocation().getName());
        }
        if (request.getPaymentMethod() == PaymentMethod.CASH && captain.isBlockedForCash()) {
            return "blocked for cash rides (owes " + captain.getDuesOwed() + ")";
        }
        if (excludedCaptainIds != null && excludedCaptainIds.contains(captain.getId())) {
            return "already rejected or cancelled this ride";
        }
        return null;
    }

    public int countEligibleCaptainsNear(List<Captain> allCaptains, RideRequest request, LocalDateTime now) {
        int count = 0;
        for (Captain captain : allCaptains) {
            if (ineligibilityReason(captain, request, Set.of(), now) == null) {
                count++;
            }
        }
        return count;
    }

    public Captain dispatch(Ride ride, List<Captain> allCaptains, Set<String> excludedCaptainIds,
                            LocalDateTime now, List<String> offerLogOut)
            throws NoCaptainAvailableException, InvalidRideStatusException {
        Objects.requireNonNull(ride, "Ride cannot be null");
        Objects.requireNonNull(allCaptains, "Captains list cannot be null");
        Objects.requireNonNull(excludedCaptainIds, "Excluded captains set cannot be null");
        Objects.requireNonNull(now, "Time cannot be null");

        RideRequest request = ride.getRequest();
        List<Captain> candidates = new ArrayList<>();

        for (Captain captain : allCaptains) {
            String reason = ineligibilityReason(captain, request, excludedCaptainIds, now);
            if (reason == null) {
                candidates.add(captain);
            } else if (offerLogOut != null) {
                offerLogOut.add("Skipped " + captain.getId() + " (" + captain.getName() + "): " + reason);
            }
        }

        candidates.sort(Comparator
                .comparingDouble((Captain c) -> c.getLocation().distanceTo(request.getPickup()))
                .thenComparing(Captain::getId));

        int rejections = 0;
        double tripKm = request.getEstimatedDistanceKm();

        for (Captain candidate : candidates) {
            double pickupDistKm = candidate.getLocation().distanceTo(request.getPickup());
            candidate.recordOfferReceived();

            if (tripKm > candidate.getMaxPreferredTripKm()) {
                rejections++;
                excludedCaptainIds.add(candidate.getId());
                if (offerLogOut != null) {
                    offerLogOut.add(String.format(Locale.US,
                            "Offer to %s (%s, %.2f km away): REJECTED (trip %.2f km > max preferred %.1f km)",
                            candidate.getId(), candidate.getName(), pickupDistKm,
                            tripKm, candidate.getMaxPreferredTripKm()));
                }
                if (rejections >= MAX_REJECTIONS) {
                    ride.cancel(CancellationReason.NO_CAPTAIN_AVAILABLE,
                            CancellationReason.Party.SYSTEM, Money.ZERO, now);
                    throw new NoCaptainAvailableException(
                            "No captain accepted ride " + ride.getId() + " after " + rejections + " rejections");
                }
                continue;
            }

            try {
                boolean peak = ServiceArea.isPeakHour(now);
                boolean congested = ServiceArea.isCongestedZone(candidate.getLocation())
                        || ServiceArea.isCongestedZone(request.getPickup());
                long etaMinutes = candidate.getVehicle().travelMinutes(pickupDistKm, peak, congested);
                LocalDateTime eta = now.plusMinutes(etaMinutes);

                candidate.acceptRide(ride.getId(), now);
                ride.assignCaptain(candidate, now, eta);

                if (offerLogOut != null) {
                    offerLogOut.add(String.format(Locale.US,
                            "Offer to %s (%s, %.2f km away): ACCEPTED (ETA %d min at %s)",
                            candidate.getId(), candidate.getName(), pickupDistKm,
                            etaMinutes, eta.toLocalTime()));
                }
                return candidate;
            } catch (Exception e) {
                rejections++;
                excludedCaptainIds.add(candidate.getId());
                if (offerLogOut != null) {
                    offerLogOut.add("Offer to " + candidate.getId() + " failed: " + e.getMessage());
                }
                if (rejections >= MAX_REJECTIONS) {
                    break;
                }
            }
        }

        ride.cancel(CancellationReason.NO_CAPTAIN_AVAILABLE,
                CancellationReason.Party.SYSTEM, Money.ZERO, now);
        throw new NoCaptainAvailableException("No eligible captain available for ride " + ride.getId());
    }
}
