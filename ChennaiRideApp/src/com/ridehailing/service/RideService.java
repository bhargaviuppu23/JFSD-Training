package com.ridehailing.service;

import com.ridehailing.exception.ActiveRideExistsException;
import com.ridehailing.exception.InvalidBookingException;
import com.ridehailing.exception.InvalidOtpException;
import com.ridehailing.exception.InvalidRideStatusException;
import com.ridehailing.exception.NoCaptainAvailableException;
import com.ridehailing.exception.OutOfServiceAreaException;
import com.ridehailing.exception.PaymentPendingException;
import com.ridehailing.exception.RideHailingException;
import com.ridehailing.model.common.Location;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.common.ServiceArea;
import com.ridehailing.model.payment.Payable;
import com.ridehailing.model.payment.PaymentMethod;
import com.ridehailing.model.payment.PaymentStatus;
import com.ridehailing.model.ride.CancellationReason;
import com.ridehailing.model.ride.FareEstimate;
import com.ridehailing.model.ride.FareReceipt;
import com.ridehailing.model.ride.OutstandingFee;
import com.ridehailing.model.ride.Ride;
import com.ridehailing.model.ride.RideRequest;
import com.ridehailing.model.ride.RideStatus;
import com.ridehailing.model.user.Captain;
import com.ridehailing.model.user.Customer;
import com.ridehailing.model.user.User;
import com.ridehailing.model.vehicle.VehicleType;
import com.ridehailing.notification.Notifier;
import com.ridehailing.notification.RideEvent;
import com.ridehailing.time.SimulatedClock;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;

/**
 * Orchestrates booking, captain matching, trip execution, cancellations, payments,
 * and notifications without ever checking concrete Notifier types.
 */
public class RideService {

    public static final double MIN_TRIP_KM = 0.5;
    public static final double MAX_TRIP_KM = 60.0;
    public static final double MAX_PICKUP_FROM_CUSTOMER_KM = 1.0;
    public static final long FREE_CANCEL_MINUTES = 2;
    public static final long NO_SHOW_WAIT_MINUTES = 5;

    private final CustomerService customerService;
    private final CaptainService captainService;
    private final FareService fareService;
    private final MatchingService matchingService;
    private final PaymentService paymentService;
    private final SimulatedClock clock;
    private final Random random;
    private final List<Notifier> notifiers;

    private final List<Ride> allRides = new ArrayList<>();
    private final Map<String, Set<String>> excludedCaptainsByRideId = new HashMap<>();

    public RideService(CustomerService customerService,
                       CaptainService captainService,
                       FareService fareService,
                       MatchingService matchingService,
                       PaymentService paymentService,
                       SimulatedClock clock,
                       Random random,
                       List<Notifier> notifiers) {
        this.customerService = Objects.requireNonNull(customerService);
        this.captainService = Objects.requireNonNull(captainService);
        this.fareService = Objects.requireNonNull(fareService);
        this.matchingService = Objects.requireNonNull(matchingService);
        this.paymentService = Objects.requireNonNull(paymentService);
        this.clock = Objects.requireNonNull(clock);
        this.random = Objects.requireNonNull(random);
        this.notifiers = List.copyOf(Objects.requireNonNull(notifiers));
    }

    public List<FareEstimate> showAllFareEstimates(Location pickup, Location drop)
            throws OutOfServiceAreaException {
        ServiceArea.validateTripPoints(pickup, drop);
        LocalDateTime now = clock.now();
        List<FareEstimate> estimates = new ArrayList<>();
        for (VehicleType type : VehicleType.values()) {
            int openNear = countOpenRequestsNear(pickup);
            int freeNear = countFreeCaptainsNear(pickup, type, now);
            double surge = fareService.calculateSurge(pickup, now, openNear, freeNear);
            estimates.add(fareService.estimateFare(type, pickup, drop, surge, now));
        }
        return estimates;
    }

    /**
     * Overloaded bookRide #1: defaults payment method to Cash and no coupon.
     */
    public Ride bookRide(Customer customer, Location pickup, Location drop,
                         VehicleType vehicleType, int passengers) throws RideHailingException {
        return bookRide(customer, pickup, drop, vehicleType, passengers, PaymentMethod.CASH);
    }

    /**
     * Overloaded bookRide #2: accepts payment method and no coupon.
     */
    public Ride bookRide(Customer customer, Location pickup, Location drop,
                         VehicleType vehicleType, int passengers,
                         PaymentMethod paymentMethod) throws RideHailingException {
        return bookRide(customer, pickup, drop, vehicleType, passengers, paymentMethod, null);
    }

    /**
     * Overloaded bookRide #3: accepts payment method and optional coupon code.
     */
    public Ride bookRide(Customer customer, Location pickup, Location drop,
                         VehicleType vehicleType, int passengers,
                         PaymentMethod paymentMethod, String couponCode)
            throws RideHailingException {
        Objects.requireNonNull(customer, "Customer cannot be null");
        Objects.requireNonNull(pickup, "Pickup cannot be null");
        Objects.requireNonNull(drop, "Drop cannot be null");
        Objects.requireNonNull(vehicleType, "VehicleType cannot be null");
        Objects.requireNonNull(paymentMethod, "PaymentMethod cannot be null");

        LocalDateTime now = clock.now();

        // Rule 1: Pickup and drop inside Chennai Metro
        ServiceArea.validateTripPoints(pickup, drop);

        // Rule 2: Trip distance between 0.5 km and 60 km
        double km = pickup.distanceTo(drop);
        if (km < MIN_TRIP_KM || km > MAX_TRIP_KM) {
            throw new InvalidBookingException(String.format(java.util.Locale.US,
                    "Trip distance %.2f km must be between %.1f km and %.1f km",
                    km, MIN_TRIP_KM, MAX_TRIP_KM));
        }

        // Rule 3 & 4: No active ride and no PAYMENT_PENDING ride
        for (Ride existing : customer.getRideHistory()) {
            if (existing.getStatus() == RideStatus.PAYMENT_PENDING) {
                throw new PaymentPendingException(
                        "Customer " + customer.getId() + " has an unpaid ride "
                                + existing.getId() + " in PAYMENT_PENDING");
            }
            if (existing.getStatus().isActive()) {
                throw new ActiveRideExistsException(
                        "Customer " + customer.getId() + " already has an active ride: "
                                + existing.getId() + " (" + existing.getStatus() + ")");
            }
        }

        // Rule 5: Passengers within vehicle seat capacity
        if (!vehicleType.canCarry(passengers)) {
            throw new InvalidBookingException(
                    vehicleType.getDisplayName() + " can carry at most "
                            + vehicleType.getSeats() + " passenger(s); requested " + passengers);
        }

        // Rule 6: Pickup within 1 km of customer's current location
        if (!customer.getLocation().isWithinKm(pickup, MAX_PICKUP_FROM_CUSTOMER_KM)) {
            throw new InvalidBookingException(String.format(java.util.Locale.US,
                    "Pickup %s is %.2f km away from customer's location %s (max %.1f km)",
                    pickup.getName(), customer.getLocation().distanceTo(pickup),
                    customer.getLocation().getName(), MAX_PICKUP_FROM_CUSTOMER_KM));
        }

        // Rule 7: Coupon validity and single-use check
        if (couponCode != null && !couponCode.isBlank()) {
            String normalized = couponCode.trim().toUpperCase(java.util.Locale.ROOT);
            if (!fareService.isValidCoupon(normalized)) {
                throw new InvalidBookingException("Unknown coupon code: " + normalized);
            }
            if (customer.hasUsedCoupon(normalized)) {
                throw new InvalidBookingException(
                        "Coupon " + normalized + " has already been used by " + customer.getId());
            }
        }

        int openRequestsNear = countOpenRequestsNear(pickup);
        int freeCaptainsNear = countFreeCaptainsNear(pickup, vehicleType, now);
        double surge = fareService.calculateSurge(pickup, now, openRequestsNear, freeCaptainsNear);
        FareEstimate estimate = fareService.estimateFare(vehicleType, pickup, drop, surge, now);

        RideRequest request = new RideRequest(customer, pickup, drop, vehicleType,
                passengers, paymentMethod, couponCode, now);
        String otp = String.format("%04d", 1000 + random.nextInt(9000));
        Ride ride = new Ride(request, otp, surge, estimate, now);

        allRides.add(ride);
        customer.addRideToHistory(ride);
        excludedCaptainsByRideId.put(ride.getId(), new HashSet<>());

        sendNotification(customer, RideEvent.RIDE_BOOKED,
                "Ride " + ride.getId() + " booked (" + pickup.getName() + " -> " + drop.getName() + ")");
        return ride;
    }

    public Captain dispatchRide(Ride ride, List<String> offerLogOut)
            throws NoCaptainAvailableException, InvalidRideStatusException {
        Objects.requireNonNull(ride, "Ride cannot be null");
        Set<String> excluded = excludedCaptainsByRideId.computeIfAbsent(ride.getId(), k -> new HashSet<>());
        try {
            Captain assigned = matchingService.dispatch(
                    ride, captainService.getAllCaptains(), excluded, clock.now(), offerLogOut);
            sendNotification(ride.getRequest().getCustomer(), RideEvent.CAPTAIN_ASSIGNED,
                    "Captain " + assigned.getName() + " (" + assigned.getVehicle().getRegistrationNumber()
                            + ") assigned to " + ride.getId() + ". OTP: "
                            + ride.revealOtpTo(ride.getRequest().getCustomer()));
            sendNotification(assigned, RideEvent.CAPTAIN_ASSIGNED,
                    "New ride assigned: " + ride.getId() + " pickup at "
                            + ride.getRequest().getPickup().getName());
            return assigned;
        } catch (NoCaptainAvailableException e) {
            sendNotification(ride.getRequest().getCustomer(), RideEvent.RIDE_CANCELLED,
                    "Ride " + ride.getId() + " cancelled: " + e.getMessage());
            throw e;
        }
    }

    public void captainCancelAndReassign(Ride ride, List<String> offerLogOut)
            throws RideHailingException {
        Objects.requireNonNull(ride, "Ride cannot be null");
        Captain previous = ride.getCaptain();
        if (previous == null) {
            throw new InvalidRideStatusException("No captain assigned to ride " + ride.getId());
        }
        LocalDateTime now = clock.now();
        excludedCaptainsByRideId.computeIfAbsent(ride.getId(), k -> new HashSet<>())
                .add(previous.getId());
        previous.releaseCancelledRide(previous.getLocation());
        ride.resetToRequestedForReassignment(now,
                "Captain " + previous.getId() + " cancelled after accepting; returning to matching");
        dispatchRide(ride, offerLogOut);
    }

    public void markCaptainArrived(Ride ride) throws InvalidRideStatusException {
        Objects.requireNonNull(ride, "Ride cannot be null");
        if (ride.getCaptain() == null) {
            throw new InvalidRideStatusException("No captain assigned to ride " + ride.getId());
        }
        ride.getCaptain().reachPickup(ride.getRequest().getPickup());
        ride.markArrived(clock.now());
        sendNotification(ride.getRequest().getCustomer(), RideEvent.CAPTAIN_ARRIVED,
                "Captain " + ride.getCaptain().getName() + " has arrived at "
                        + ride.getRequest().getPickup().getName());
    }

    public void startRide(Ride ride, String enteredOtp) throws RideHailingException {
        Objects.requireNonNull(ride, "Ride cannot be null");
        LocalDateTime now = clock.now();
        double km = ride.getRequest().getEstimatedDistanceKm();
        boolean peak = ServiceArea.isPeakHour(now);
        boolean congested = ServiceArea.isCongestedZone(ride.getRequest().getPickup())
                || ServiceArea.isCongestedZone(ride.getCurrentPlannedDrop());
        long estMinutes = ride.getCaptain().getVehicle().travelMinutes(km, peak, congested);

        try {
            ride.start(enteredOtp, now, estMinutes);
            ride.getRequest().getCustomer().updateLocation(ride.getRequest().getPickup());
            sendNotification(ride.getRequest().getCustomer(), RideEvent.RIDE_STARTED,
                    "Ride " + ride.getId() + " started toward " + ride.getCurrentPlannedDrop().getName());
            sendNotification(ride.getCaptain(), RideEvent.RIDE_STARTED,
                    "Trip started for " + ride.getId());
        } catch (InvalidOtpException e) {
            if (ride.getStatus() == RideStatus.CANCELLED && ride.getCaptain() != null) {
                ride.getCaptain().releaseCancelledRide(ride.getCaptain().getLocation());
                sendNotification(ride.getRequest().getCustomer(), RideEvent.RIDE_CANCELLED,
                        "Ride " + ride.getId() + " auto-cancelled after 3 wrong OTP attempts (no fee)");
                sendNotification(ride.getCaptain(), RideEvent.RIDE_CANCELLED,
                        "Ride " + ride.getId() + " auto-cancelled due to OTP failure");
            }
            throw e;
        }
    }

    public void changeDestination(Ride ride, Location newDrop) throws RideHailingException {
        Objects.requireNonNull(ride, "Ride cannot be null");
        Objects.requireNonNull(newDrop, "New drop cannot be null");
        if (!ServiceArea.isInside(newDrop)) {
            throw new OutOfServiceAreaException(
                    "New destination is outside Chennai Metro service area: " + newDrop);
        }
        LocalDateTime now = clock.now();
        double remainingKm = ride.getRequest().getPickup().distanceTo(newDrop);
        boolean peak = ServiceArea.isPeakHour(now);
        boolean congested = ServiceArea.isCongestedZone(newDrop);
        long legMinutes = ride.getCaptain().getVehicle().travelMinutes(Math.max(1.0, remainingKm * 0.6), peak, congested);

        ride.changeDestination(newDrop, now, legMinutes);
        sendNotification(ride.getCaptain(), RideEvent.DESTINATION_CHANGED,
                "Ride " + ride.getId() + " destination updated to " + newDrop.getName());
    }

    public void endRideEarly(Ride ride) throws InvalidRideStatusException {
        Objects.requireNonNull(ride, "Ride cannot be null");
        ride.endEarly(clock.now());
    }

    public PaymentStatus completeAndPay(Ride ride) throws RideHailingException {
        Objects.requireNonNull(ride, "Ride cannot be null");
        LocalDateTime now = clock.now();
        if (ride.getStatus() == RideStatus.IN_PROGRESS) {
            if (!ride.isEndedEarly()) {
                ride.reachDestination(now);
            }
            long actualMinutes = Math.max(1L, Duration.between(ride.getStartedAt(), now).toMinutes());
            long waitingMinutes = ride.getArrivedAt() != null
                    ? Math.max(0L, Duration.between(ride.getArrivedAt(), ride.getStartedAt()).toMinutes())
                    : 0L;
            FareReceipt receipt = fareService.buildReceipt(
                    ride, actualMinutes, waitingMinutes,
                    ride.getRequest().getCustomer().getOutstandingFees());
            ride.attachReceipt(receipt);
        }
        return executePayment(ride, ride.getRequest().getPaymentMethod(), now);
    }

    public PaymentStatus retryPayment(Ride ride, PaymentMethod method) throws RideHailingException {
        Objects.requireNonNull(ride, "Ride cannot be null");
        Objects.requireNonNull(method, "PaymentMethod cannot be null");
        return executePayment(ride, method, clock.now());
    }

    private PaymentStatus executePayment(Ride ride, PaymentMethod method, LocalDateTime now)
            throws RideHailingException {
        Payable payable = paymentService.createPayable(ride, method, now);
        try {
            PaymentStatus status = paymentService.processPayment(ride, payable, now);
            if (status == PaymentStatus.SUCCESS) {
                Location finalDrop = ride.getCurrentPlannedDrop();
                ride.getCaptain().finishRide(finalDrop, now);
                ride.getRequest().getCustomer().updateLocation(finalDrop);

                sendNotification(ride.getRequest().getCustomer(), RideEvent.RIDE_COMPLETED,
                        "Ride " + ride.getId() + " completed. Total: " + ride.getReceipt().getTotal());
                sendNotification(ride.getRequest().getCustomer(), RideEvent.PAYMENT_SUCCESS,
                        payable.resultMessage());
                sendNotification(ride.getCaptain(), RideEvent.RIDE_COMPLETED,
                        "Ride " + ride.getId() + " completed at " + finalDrop.getName());
            } else {
                sendNotification(ride.getRequest().getCustomer(), RideEvent.PAYMENT_FAILED,
                        payable.resultMessage());
            }
            return status;
        } catch (RideHailingException e) {
            sendNotification(ride.getRequest().getCustomer(), RideEvent.PAYMENT_FAILED,
                    "Payment failed for " + ride.getId() + ": " + e.getMessage());
            throw e;
        }
    }

    public Money cancelRide(Ride ride, CancellationReason reason, CancellationReason.Party party)
            throws RideHailingException {
        Objects.requireNonNull(ride, "Ride cannot be null");
        Objects.requireNonNull(reason, "CancellationReason cannot be null");
        Objects.requireNonNull(party, "Party cannot be null");

        if (!ride.getStatus().canBeCancelled()) {
            throw new InvalidRideStatusException(
                    "Ride " + ride.getId() + " in status " + ride.getStatus() + " cannot be cancelled");
        }
        if (!reason.isAllowedFor(party)) {
            throw new IllegalArgumentException(
                    "Party " + party + " cannot cancel with reason " + reason);
        }

        LocalDateTime now = clock.now();
        Money fee = Money.ZERO;
        Captain assignedCaptain = ride.getCaptain();

        if (reason == CancellationReason.CUSTOMER_CHANGED_PLANS) {
            if (ride.getStatus() == RideStatus.CAPTAIN_ARRIVED) {
                fee = ride.getRequest().getVehicleType().getLateCancelFee();
            } else if (ride.getStatus() == RideStatus.CAPTAIN_ASSIGNED && ride.getAssignedAt() != null) {
                long minutesSinceAssign = Duration.between(ride.getAssignedAt(), now).toMinutes();
                if (minutesSinceAssign > FREE_CANCEL_MINUTES) {
                    fee = ride.getRequest().getVehicleType().getLateCancelFee();
                }
            }
        } else if (reason == CancellationReason.CUSTOMER_NO_SHOW) {
            if (ride.getStatus() != RideStatus.CAPTAIN_ARRIVED || ride.getArrivedAt() == null) {
                throw new InvalidRideStatusException(
                        "No-show cancellation requires captain to be CAPTAIN_ARRIVED at pickup");
            }
            long waitedMinutes = Duration.between(ride.getArrivedAt(), now).toMinutes();
            if (waitedMinutes < NO_SHOW_WAIT_MINUTES) {
                throw new InvalidRideStatusException(
                        "Captain must wait at least " + NO_SHOW_WAIT_MINUTES
                                + " minutes before marking customer no-show (waited " + waitedMinutes + " min)");
            }
            fee = ride.getRequest().getVehicleType().getNoShowFee();
        }

        ride.cancel(reason, party, fee, now);

        if (fee.isGreaterThan(Money.ZERO) && assignedCaptain != null) {
            ride.getRequest().getCustomer().addOutstandingFee(
                    new OutstandingFee(ride.getId(), fee, assignedCaptain, reason, now));
        }

        if (assignedCaptain != null) {
            assignedCaptain.releaseCancelledRide(assignedCaptain.getLocation());
            sendNotification(assignedCaptain, RideEvent.RIDE_CANCELLED,
                    "Ride " + ride.getId() + " cancelled (" + reason + "), fee to you on next customer ride: " + fee);
        }
        sendNotification(ride.getRequest().getCustomer(), RideEvent.RIDE_CANCELLED,
                "Ride " + ride.getId() + " cancelled (" + reason + "), fee: " + fee);

        return fee;
    }

    private int countOpenRequestsNear(Location pickup) {
        int count = 0;
        for (Ride r : allRides) {
            if (r.getStatus() == RideStatus.REQUESTED
                    && r.getRequest().getPickup().isWithinKm(pickup, MatchingService.MATCH_RADIUS_KM)) {
                count++;
            }
        }
        return count;
    }

    private int countFreeCaptainsNear(Location pickup, VehicleType type, LocalDateTime now) {
        int count = 0;
        for (Captain captain : captainService.getAllCaptains()) {
            if (captain.getStatus().canReceiveOffers()
                    && (captain.getLastDropTime() == null || !now.isBefore(captain.getLastDropTime()))
                    && captain.getVehicle().getType() == type
                    && captain.getLocation().isWithinKm(pickup, MatchingService.MATCH_RADIUS_KM)) {
                count++;
            }
        }
        return count;
    }

    private void sendNotification(User recipient, RideEvent event, String message) {
        for (Notifier notifier : notifiers) {
            if (notifier.handles(event)) {
                notifier.notify(recipient, event, message);
            }
        }
    }

    public List<Ride> getAllRides() {
        return Collections.unmodifiableList(allRides);
    }
}
