package com.ridehailing.check;

import com.ridehailing.exception.ActiveRideExistsException;
import com.ridehailing.exception.CaptainBusyException;
import com.ridehailing.exception.InsufficientWalletBalanceException;
import com.ridehailing.exception.InvalidBookingException;
import com.ridehailing.exception.InvalidOtpException;
import com.ridehailing.exception.InvalidRideStatusException;
import com.ridehailing.exception.OutOfServiceAreaException;
import com.ridehailing.exception.RideHailingException;
import com.ridehailing.model.common.ChennaiPlaces;
import com.ridehailing.model.common.Location;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.payment.CashPayment;
import com.ridehailing.model.payment.Payable;
import com.ridehailing.model.payment.PaymentMethod;
import com.ridehailing.model.ride.CancellationReason;
import com.ridehailing.model.ride.FareReceipt;
import com.ridehailing.model.ride.OutstandingFee;
import com.ridehailing.model.ride.Ride;
import com.ridehailing.model.ride.RideRequest;
import com.ridehailing.model.ride.RideStatus;
import com.ridehailing.model.user.Captain;
import com.ridehailing.model.user.Customer;
import com.ridehailing.model.vehicle.Auto;
import com.ridehailing.model.vehicle.Bike;
import com.ridehailing.model.vehicle.CabEconomy;
import com.ridehailing.model.vehicle.VehicleType;
import com.ridehailing.notification.NotificationLog;
import com.ridehailing.notification.PushNotifier;
import com.ridehailing.notification.RideEvent;
import com.ridehailing.notification.SmsNotifier;
import com.ridehailing.notification.WhatsAppNotifier;
import com.ridehailing.service.CaptainService;
import com.ridehailing.service.CustomerService;
import com.ridehailing.service.EarningsService;
import com.ridehailing.service.FareService;
import com.ridehailing.service.MatchingService;
import com.ridehailing.service.PaymentService;
import com.ridehailing.service.RatingService;
import com.ridehailing.service.RideService;
import com.ridehailing.time.SimulatedClock;

import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Automated self-check test runner verifying all 25 required checks plus additional invariants.
 */
public class SelfCheck {

    private int passed = 0;
    private int failed = 0;

    public static void main(String[] args) {
        System.setOut(new PrintStream(System.out, true, StandardCharsets.UTF_8));
        boolean allPassed = new SelfCheck().runAll();
        if (!allPassed) {
            System.exit(1);
        }
    }

    public boolean runAll() {
        System.out.println("================ CHENNAI RIDE APP SELF-CHECK ================");

        // Check 1: Money.of("10.005") -> ₹10.01
        check("1. Money.of(\"10.005\") rounds HALF_UP to ₹10.01",
                Money.of("10.005").equals(Money.of("10.01"))
                        && "₹10.01".equals(Money.of("10.005").toString()));

        // Check 2: Money.of(10).minus(Money.of(20)) -> IllegalArgumentException
        check("2. Money.of(10).minus(Money.of(20)) throws IllegalArgumentException",
                throwsException(IllegalArgumentException.class, () -> Money.of(10).minus(Money.of(20))));

        // Check 3: new Bike("KA-01-AB-1234", "Splendor") -> IllegalArgumentException
        check("3. Non-TN plate throws IllegalArgumentException",
                throwsException(IllegalArgumentException.class, () -> new Bike("KA-01-AB-1234", "Splendor")));

        // Check 4: Bike, 1 km, 3 min -> Minimum fare ₹25.00
        Bike bike = new Bike("TN-09-AB-1234", "Splendor");
        check("4. Bike 1 km, 3 min hits minimum fare ₹25.00",
                bike.calculateBaseFare(1.0, 3).equals(Money.of(25)));

        // Check 5: Worked Example 1 (Day CabEconomy, 10 km, 25 min, no surge -> Total ₹238.88)
        FareService fareService = new FareService();
        FareReceipt we1 = fareService.buildReceipt(
                "WE-1", new CabEconomy("TN-09-CE-1001", "Dzire"),
                10.0, 25, 0, 1.0, false, null, List.of());
        check("5. Worked Example 1 total is ₹238.88",
                we1.getSubtotal().equals(Money.of("227.50"))
                        && we1.getGst().equals(Money.of("11.38"))
                        && we1.getTotal().equals(Money.of("238.88")));

        // Check 6: Worked Example 2 (Night Auto, 8 km, 20 min, surge 1.2, waited 6 min, FIRSTRIDE, ₹25 fee -> ₹178.00)
        Captain feeCaptain = new Captain("FeeCap", "+91 98400 00001", ChennaiPlaces.EGMORE,
                new Auto("TN-09-AU-1001", "RE"));
        OutstandingFee oldNoShow = new OutstandingFee("OLD-1", Money.of(25), feeCaptain,
                CancellationReason.CUSTOMER_NO_SHOW, LocalDateTime.of(2026, 3, 15, 10, 0));
        FareReceipt we2 = fareService.buildReceipt(
                "WE-2", new Auto("TN-09-AU-1002", "RE"),
                8.0, 20, 6, 1.2, true, "FIRSTRIDE", List.of(oldNoShow));
        check("6. Worked Example 2 total is ₹178.00",
                we2.getFareBeforeSurge().equals(Money.of("133.00"))
                        && we2.getWaitingCharge().equals(Money.of("3.00"))
                        && we2.getSurgeCharge().equals(Money.of("26.60"))
                        && we2.getNightCharge().equals(Money.of("31.92"))
                        && we2.getTripFare().equals(Money.of("194.52"))
                        && we2.getCouponDiscount().equals(Money.of("50.00"))
                        && we2.getSubtotal().equals(Money.of("169.52"))
                        && we2.getGst().equals(Money.of("8.48"))
                        && we2.getTotal().equals(Money.of("178.00")));

        // Check 7: Surge: peak, hotspot, 4 open requests, 2 free captains -> 1.8
        double surge7 = fareService.calculateSurge(
                ChennaiPlaces.CHENNAI_CENTRAL, LocalDateTime.of(2026, 3, 15, 9, 0), 4, 2);
        check("7. Surge (peak, hotspot, 4 open, 2 free) == 1.8",
                Double.compare(surge7, 1.8) == 0);

        // Check 8: Surge with 0 free captains at 3 PM -> 1.5
        double surge8 = fareService.calculateSurge(
                ChennaiPlaces.EGMORE, LocalDateTime.of(2026, 3, 15, 15, 0), 0, 0);
        check("8. Surge (0 free captains at 3 PM) == 1.5",
                Double.compare(surge8, 1.5) == 0);

        // Shared sandbox services for lifecycle checks
        TestHarness h = new TestHarness(LocalDateTime.of(2026, 3, 15, 10, 0));

        // Check 9: Booking with an active ride -> ActiveRideExistsException
        boolean check9 = false;
        try {
            Ride active = h.rideService.bookRide(h.c1, ChennaiPlaces.EGMORE, ChennaiPlaces.TAMBARAM,
                    VehicleType.CAB_ECONOMY, 1);
            try {
                h.rideService.bookRide(h.c1, ChennaiPlaces.EGMORE, ChennaiPlaces.T_NAGAR,
                        VehicleType.BIKE, 1);
            } catch (ActiveRideExistsException e) {
                check9 = true;
            }
            h.rideService.cancelRide(active, CancellationReason.CUSTOMER_CHANGED_PLANS,
                    CancellationReason.Party.CUSTOMER);
        } catch (Exception ignored) {
            check9 = false;
        }
        check("9. Booking with an active ride throws ActiveRideExistsException", check9);

        // Check 10: 4 passengers on an Auto -> InvalidBookingException
        check("10. 4 passengers on an Auto throws InvalidBookingException",
                throwsException(InvalidBookingException.class, () ->
                        h.rideService.bookRide(h.c1, ChennaiPlaces.EGMORE, ChennaiPlaces.T_NAGAR,
                                VehicleType.AUTO, 4)));

        // Check 11: Calling start() while CAPTAIN_ASSIGNED -> InvalidRideStatusException
        boolean check11 = false;
        try {
            Ride r11 = h.rideService.bookRide(h.c1, ChennaiPlaces.EGMORE, ChennaiPlaces.T_NAGAR,
                    VehicleType.CAB_ECONOMY, 1);
            h.rideService.dispatchRide(r11, new ArrayList<>());
            try {
                r11.start(r11.revealOtpTo(h.c1), h.clock.now(), 15);
            } catch (InvalidRideStatusException e) {
                check11 = true;
            }
            h.rideService.cancelRide(r11, CancellationReason.CUSTOMER_CHANGED_PLANS,
                    CancellationReason.Party.CUSTOMER);
        } catch (Exception ignored) {
            check11 = false;
        }
        check("11. Calling start() while CAPTAIN_ASSIGNED throws InvalidRideStatusException", check11);

        // Check 12: Cancelling an IN_PROGRESS ride -> InvalidRideStatusException
        // Check 14: Changing destination twice -> second call throws
        // Check 17: Paying a COMPLETED ride again -> InvalidRideStatusException
        // Check 19: Captain on a ride calls goOffline() -> CaptainBusyException
        boolean check12 = false;
        boolean check14 = false;
        boolean check17 = false;
        boolean check19 = false;
        try {
            Ride rFlow = h.rideService.bookRide(h.c1, ChennaiPlaces.EGMORE, ChennaiPlaces.TAMBARAM,
                    VehicleType.CAB_ECONOMY, 1, PaymentMethod.CASH);
            h.rideService.dispatchRide(rFlow, new ArrayList<>());
            h.clock.advanceTo(rFlow.getExpectedArrivalAt());
            h.rideService.markCaptainArrived(rFlow);
            h.rideService.startRide(rFlow, rFlow.revealOtpTo(h.c1));

            // Check 19: Captain on a ride calls goOffline()
            try {
                rFlow.getCaptain().goOffline();
            } catch (CaptainBusyException e) {
                check19 = true;
            }

            // Check 12: Cancelling IN_PROGRESS ride
            try {
                h.rideService.cancelRide(rFlow, CancellationReason.CUSTOMER_CHANGED_PLANS,
                        CancellationReason.Party.CUSTOMER);
            } catch (InvalidRideStatusException e) {
                check12 = true;
            }

            // Check 14: Change destination twice
            h.clock.advanceMinutes(3);
            h.rideService.changeDestination(rFlow, ChennaiPlaces.GUINDY);
            try {
                h.rideService.changeDestination(rFlow, ChennaiPlaces.ADYAR);
            } catch (InvalidRideStatusException e) {
                check14 = true;
            }

            h.clock.advanceTo(rFlow.getExpectedDropAt());
            h.rideService.completeAndPay(rFlow);

            // Check 17: Paying a COMPLETED ride again
            try {
                h.paymentService.processPayment(rFlow, new CashPayment(rFlow.getCaptain()), h.clock.now());
            } catch (InvalidRideStatusException e) {
                check17 = true;
            }
        } catch (Exception ignored) {
            // assertions remain false
        }
        check("12. Cancelling an IN_PROGRESS ride throws InvalidRideStatusException", check12);

        // Check 13: Third wrong OTP -> CANCELLED with OTP_FAILED, fee ₹0
        boolean check13 = false;
        try {
            h.c1.updateLocation(ChennaiPlaces.EGMORE);
            h.ecoCap.goOffline();
            h.ecoCap.goOnline(ChennaiPlaces.EGMORE, h.clock.now());
            Ride r13 = h.rideService.bookRide(h.c1, ChennaiPlaces.EGMORE, ChennaiPlaces.T_NAGAR,
                    VehicleType.CAB_ECONOMY, 1);
            h.rideService.dispatchRide(r13, new ArrayList<>());
            h.clock.advanceTo(r13.getExpectedArrivalAt());
            h.rideService.markCaptainArrived(r13);
            String realOtp = r13.revealOtpTo(h.c1);
            String wrong = "0000".equals(realOtp) ? "1111" : "0000";
            for (int i = 0; i < 3; i++) {
                try {
                    h.rideService.startRide(r13, wrong);
                } catch (InvalidOtpException ignored) {
                    // expected
                }
            }
            check13 = r13.getStatus() == RideStatus.CANCELLED
                    && r13.getCancellationReason() == CancellationReason.OTP_FAILED
                    && r13.getCancellationFee().equals(Money.ZERO);
        } catch (Exception ignored) {
            check13 = false;
        }
        check("13. Third wrong OTP auto-cancels with OTP_FAILED and fee ₹0.00", check13);
        check("14. Changing destination twice throws on second call", check14);

        // Check 15: Customer cancels within 2 min -> Fee ₹0
        boolean check15 = false;
        try {
            Ride r15 = h.rideService.bookRide(h.c1, ChennaiPlaces.EGMORE, ChennaiPlaces.T_NAGAR,
                    VehicleType.CAB_ECONOMY, 1);
            h.rideService.dispatchRide(r15, new ArrayList<>());
            h.clock.advanceMinutes(1);
            Money fee15 = h.rideService.cancelRide(r15, CancellationReason.CUSTOMER_CHANGED_PLANS,
                    CancellationReason.Party.CUSTOMER);
            check15 = fee15.equals(Money.ZERO);
        } catch (Exception ignored) {
            check15 = false;
        }
        check("15. Customer cancels within 2 min -> Fee ₹0.00", check15);

        // Check 16: Wallet ₹50, fare ₹238.88 -> InsufficientWalletBalanceException, balance still ₹50
        Customer poorCustomer = new Customer("PoorUser", "+91 98499 99999", "poor@okaxis",
                ChennaiPlaces.EGMORE, Money.of(50));
        boolean check16 = false;
        try {
            poorCustomer.debitWallet(Money.of("238.88"));
        } catch (InsufficientWalletBalanceException e) {
            check16 = poorCustomer.getWalletBalance().equals(Money.of(50))
                    && e.getBalance().equals(Money.of(50))
                    && e.getRequired().equals(Money.of("238.88"));
        }
        check("16. Wallet ₹50 debit ₹238.88 throws InsufficientWalletBalanceException, balance unchanged", check16);
        check("17. Paying a COMPLETED ride again throws InvalidRideStatusException", check17);

        // Check 18: Captain with ₹540 dues on a cash ride -> Not eligible
        Captain highDuesCap = new Captain("HighDues", "+91 98488 88888", ChennaiPlaces.EGMORE,
                new Auto("TN-09-HD-5400", "RE"), 60.0, 0, 0, Money.of(540));
        highDuesCap.verifyKyc();
        boolean check18 = false;
        try {
            highDuesCap.goOnline(ChennaiPlaces.EGMORE, h.clock.now());
            RideRequest cashReq = new RideRequest(h.c1, ChennaiPlaces.EGMORE, ChennaiPlaces.T_NAGAR,
                    VehicleType.AUTO, 1, PaymentMethod.CASH, null, h.clock.now());
            String reason = h.matchingService.ineligibilityReason(highDuesCap, cashReq, Set.of(), h.clock.now());
            check18 = reason != null && reason.contains("blocked for cash");
        } catch (Exception ignored) {
            check18 = false;
        }
        check("18. Captain with ₹540 dues is ineligible for cash ride", check18);
        check("19. Captain on a ride calling goOffline() throws CaptainBusyException", check19);

        // Check 20: Rating a cancelled ride -> InvalidRideStatusException
        boolean check20 = false;
        try {
            Ride r20 = h.rideService.bookRide(h.c1, ChennaiPlaces.EGMORE, ChennaiPlaces.T_NAGAR,
                    VehicleType.CAB_ECONOMY, 1);
            h.rideService.cancelRide(r20, CancellationReason.CUSTOMER_CHANGED_PLANS,
                    CancellationReason.Party.CUSTOMER);
            try {
                h.ratingService.rateCaptain(r20, 5);
            } catch (InvalidRideStatusException e) {
                check20 = true;
            }
        } catch (Exception ignored) {
            check20 = false;
        }
        check("20. Rating a cancelled ride throws InvalidRideStatusException", check20);

        // Check 21: SmsNotifier.handles(RIDE_STARTED) -> false
        SmsNotifier smsNotifier = new SmsNotifier(new NotificationLog());
        check("21. SmsNotifier.handles(RIDE_STARTED) is false",
                !smsNotifier.handles(RideEvent.RIDE_STARTED)
                        && smsNotifier.handles(RideEvent.CAPTAIN_ASSIGNED));

        // Check 22: Another customer asks for the OTP -> IllegalArgumentException
        boolean check22 = false;
        try {
            Ride r22 = h.rideService.bookRide(h.c1, ChennaiPlaces.EGMORE, ChennaiPlaces.T_NAGAR,
                    VehicleType.CAB_ECONOMY, 1);
            check22 = throwsException(IllegalArgumentException.class, () -> r22.revealOtpTo(h.c2));
            h.rideService.cancelRide(r22, CancellationReason.CUSTOMER_CHANGED_PLANS,
                    CancellationReason.Party.CUSTOMER);
        } catch (Exception ignored) {
            check22 = false;
        }
        check("22. Another customer asking for OTP throws IllegalArgumentException", check22);

        // Check 23: getRideHistory().add(...) -> UnsupportedOperationException
        check("23. getRideHistory() is unmodifiable (UnsupportedOperationException)",
                throwsException(UnsupportedOperationException.class, () ->
                        h.c1.getRideHistory().add(null)));

        // Check 24: Two Money.of(20) objects -> equals is true
        check("24. Two Money.of(20) objects are equal",
                Money.of(20).equals(Money.of("20.00"))
                        && Money.of(20).hashCode() == Money.of("20.00").hashCode());

        // Check 25: End of the day -> EarningsService.isBalanced() is true
        check("25. EarningsService.isBalanced() is true", h.earningsService.isBalanced());

        // Bonus Check 26: Worked Example 3 exact cash split & balance
        EarningsService splitEs = new EarningsService();
        Captain rideCap = new Captain("RideCap", "+91 98477 77771", ChennaiPlaces.EGMORE,
                new Auto("TN-09-WE-0003", "RE"));
        Ride weRide = new Ride(new RideRequest(h.c1, ChennaiPlaces.EGMORE, ChennaiPlaces.T_NAGAR,
                VehicleType.AUTO, 1, PaymentMethod.CASH, "FIRSTRIDE", h.clock.now()),
                "1234", 1.2, fareService.estimateFare(VehicleType.AUTO, ChennaiPlaces.EGMORE,
                ChennaiPlaces.T_NAGAR, 1.2, h.clock.now()), h.clock.now());
        weRide.attachReceipt(we2);
        try {
            weRide.assignCaptain(rideCap, h.clock.now(), h.clock.now());
        } catch (InvalidRideStatusException ignored) {
        }
        splitEs.recordPaidRide(weRide, PaymentMethod.CASH);
        EarningsService.DayEarnings rideCapEarn = splitEs.getEarningsByCaptain().get(rideCap.getId());
        EarningsService.DayEarnings feeCapEarn = splitEs.getEarningsByCaptain().get(feeCaptain.getId());
        check("26. Worked Example 3 cash split & books balanced",
                rideCapEarn.getRideEarnings().equals(Money.of("115.62"))
                        && feeCapEarn.getFeeEarnings().equals(Money.of("20.00"))
                        && splitEs.getTotalPlatformCommission().equals(Money.of("33.90"))
                        && splitEs.getTotalGst().equals(Money.of("8.48"))
                        && rideCap.getDuesOwed().equals(Money.of("62.38"))
                        && splitEs.isBalanced());

        // Bonus Check 27: OutOfServiceAreaException outside Chennai Metro
        check("27. Mahabalipuram drop throws OutOfServiceAreaException",
                throwsException(OutOfServiceAreaException.class, () ->
                        h.rideService.bookRide(h.c1, ChennaiPlaces.EGMORE, ChennaiPlaces.MAHABALIPURAM,
                                VehicleType.CAB_ECONOMY, 1)));

        // Bonus Check 28: Location value equality compares coordinates only
        Location locA = new Location("Label A", 13.0732, 80.2609);
        Location locB = new Location("Label B", 13.0732, 80.2609);
        check("28. Location equals() compares coordinates regardless of label",
                locA.equals(locB) && locA.hashCode() == locB.hashCode());

        // Bonus Check 29: Single-use Payable throws IllegalStateException on second pay()
        Payable singleCash = new CashPayment(rideCap);
        boolean check29 = false;
        try {
            singleCash.pay(Money.of(100));
            check29 = throwsException(IllegalStateException.class, () -> singleCash.pay(Money.of(100)));
        } catch (RideHailingException ignored) {
            check29 = false;
        }
        check("29. Reusing a Payable object throws IllegalStateException", check29);

        // Bonus Check 30: WhatsAppNotifier handles RIDE_STARTED without modifying RideService
        WhatsAppNotifier wa = new WhatsAppNotifier(new NotificationLog());
        check("30. WhatsAppNotifier handles RIDE_STARTED", wa.handles(RideEvent.RIDE_STARTED));

        System.out.println("-------------------------------------------------------------");
        System.out.println("SelfCheck Summary: PASSED = " + passed + ", FAILED = " + failed
                + " (Total = " + (passed + failed) + ")");
        System.out.println("=============================================================");
        return failed == 0;
    }

    private void check(String name, boolean condition) {
        if (condition) {
            passed++;
            System.out.println("[PASS] " + name);
        } else {
            failed++;
            System.out.println("[FAIL] " + name);
        }
    }

    @FunctionalInterface
    private interface ThrowingAction {
        void run() throws Exception;
    }

    private boolean throwsException(Class<? extends Throwable> expectedType, ThrowingAction action) {
        try {
            action.run();
            return false;
        } catch (Throwable t) {
            return expectedType.isInstance(t);
        }
    }

    private static final class TestHarness {
        final SimulatedClock clock;
        final CustomerService customerService = new CustomerService();
        final CaptainService captainService = new CaptainService();
        final FareService fareService = new FareService();
        final MatchingService matchingService = new MatchingService();
        final EarningsService earningsService = new EarningsService();
        final PaymentService paymentService;
        final RatingService ratingService = new RatingService();
        final RideService rideService;
        final Customer c1;
        final Customer c2;
        final Captain ecoCap;

        TestHarness(LocalDateTime start) {
            this.clock = new SimulatedClock(start);
            Random random = new Random(42L);
            this.paymentService = new PaymentService(random, earningsService);
            NotificationLog log = new NotificationLog();
            this.rideService = new RideService(
                    customerService, captainService, fareService, matchingService,
                    paymentService, clock, random,
                    List.of(new PushNotifier(log), new SmsNotifier(log)));
            this.c1 = customerService.registerCustomer("TestC1", "+91 98401 00001", "c1@okaxis",
                    ChennaiPlaces.EGMORE, Money.of(1000));
            this.c2 = customerService.registerCustomer("TestC2", "+91 98401 00002", "c2@okaxis",
                    ChennaiPlaces.T_NAGAR, Money.of(1000));
            this.ecoCap = captainService.registerCaptain("TestEco", "+91 98402 00001",
                    ChennaiPlaces.EGMORE, new CabEconomy("TN-09-TC-1001", "Dzire"));
            this.ecoCap.verifyKyc();
            try {
                this.ecoCap.goOnline(ChennaiPlaces.EGMORE, start);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }
    }
}
