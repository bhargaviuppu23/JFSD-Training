package com.ridehailing.app;

import com.ridehailing.exception.CaptainNotEligibleException;
import com.ridehailing.exception.InvalidOtpException;
import com.ridehailing.exception.RideHailingException;
import com.ridehailing.model.common.ChennaiPlaces;
import com.ridehailing.model.common.Location;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.payment.PaymentMethod;
import com.ridehailing.model.payment.PaymentStatus;
import com.ridehailing.model.ride.CancellationReason;
import com.ridehailing.model.ride.FareEstimate;
import com.ridehailing.model.ride.Ride;
import com.ridehailing.model.user.Captain;
import com.ridehailing.model.user.Customer;
import com.ridehailing.model.vehicle.VehicleType;
import com.ridehailing.notification.NotificationLog;
import com.ridehailing.notification.Notifier;
import com.ridehailing.notification.PushNotifier;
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
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Scanner;

/**
 * Console application simulating one full deterministic working day in Chennai
 * across all 12 required scenarios, with an optional --interactive menu mode.
 */
public class ChennaiRideApp {

    private static final long RANDOM_SEED = 20260315L;
    private static final LocalDateTime DAY_START = LocalDateTime.of(2026, 3, 15, 8, 30);

    public static void main(String[] args) {
        System.setOut(new PrintStream(System.out, true, StandardCharsets.UTF_8));

        if (args != null && args.length > 0 && "--interactive".equalsIgnoreCase(args[0])) {
            runInteractiveMode();
            return;
        }
        runSimulatedDay();
    }

    public static void runSimulatedDay() {
        SimulatedClock clock = new SimulatedClock(DAY_START);
        Random random = new Random(RANDOM_SEED);

        CustomerService customerService = new CustomerService();
        CaptainService captainService = new CaptainService();
        FareService fareService = new FareService();
        MatchingService matchingService = new MatchingService();
        EarningsService earningsService = new EarningsService();
        PaymentService paymentService = new PaymentService(random, earningsService);
        RatingService ratingService = new RatingService();

        NotificationLog notificationLog = new NotificationLog();
        List<Notifier> notifiers = List.of(
                new PushNotifier(notificationLog),
                new SmsNotifier(notificationLog),
                new WhatsAppNotifier(notificationLog)
        );

        RideService rideService = new RideService(
                customerService, captainService, fareService,
                matchingService, paymentService, clock, random, notifiers);

        ChennaiWorld world = ChennaiWorld.seed(customerService, captainService, clock.now());

        // Bank outage window for okhdfcbank between 17:00 and 17:45 (Scenario 8)
        paymentService.addBankOutage("okhdfcbank",
                LocalDateTime.of(2026, 3, 15, 17, 0),
                LocalDateTime.of(2026, 3, 15, 17, 45));

        printHeader("CHENNAI RIDE APP — SIMULATED WORKING DAY (" + clock.formattedNow() + ")");
        System.out.println("Seeded " + customerService.getAllCustomers().size() + " customers and "
                + captainService.getAllCaptains().size() + " captains.");

        // Verify KYC-pending captain fails politely when trying to go online
        try {
            captainService.goOnline(world.senthilBikeKycPending, ChennaiPlaces.VELACHERY, clock.now());
        } catch (CaptainNotEligibleException e) {
            System.out.println("[Seed Check] Friendly failure for KYC-pending captain: " + e.getMessage());
        }

        List<Ride> completedRides = new ArrayList<>();

        // ------------------------------------------------------------------
        // SCENARIO 1: Fare estimates for Egmore -> Tambaram at 9:10 AM
        // ------------------------------------------------------------------
        clock.advanceTo(LocalDateTime.of(2026, 3, 15, 9, 10));
        printHeader("SCENARIO 1: Fare Estimates Egmore -> Tambaram at " + clock.formattedNow());
        try {
            List<FareEstimate> estimates = rideService.showAllFareEstimates(
                    ChennaiPlaces.EGMORE, ChennaiPlaces.TAMBARAM);
            for (FareEstimate est : estimates) {
                System.out.println("  " + est);
            }
        } catch (RideHailingException e) {
            System.out.println("  Estimate error: " + e.getMessage());
        }

        // ------------------------------------------------------------------
        // SCENARIO 2: Happy path - Cab Economy Egmore -> Tambaram paid by Wallet
        // ------------------------------------------------------------------
        clock.advanceTo(LocalDateTime.of(2026, 3, 15, 9, 12));
        printHeader("SCENARIO 2: Happy Path (Cab Economy, Wallet) at " + clock.formattedNow());
        try {
            Ride ride2 = rideService.bookRide(world.arun, ChennaiPlaces.EGMORE, ChennaiPlaces.TAMBARAM,
                    VehicleType.CAB_ECONOMY, 2, PaymentMethod.WALLET);
            List<String> offerLog2 = new ArrayList<>();
            Captain cap2 = rideService.dispatchRide(ride2, offerLog2);
            System.out.println("Offer Log:");
            offerLog2.forEach(line -> System.out.println("  " + line));

            clock.advanceTo(ride2.getExpectedArrivalAt());
            rideService.markCaptainArrived(ride2);
            clock.advanceMinutes(1);
            String otp2 = ride2.revealOtpTo(world.arun);
            rideService.startRide(ride2, otp2);

            clock.advanceTo(ride2.getExpectedDropAt());
            PaymentStatus pay2 = rideService.completeAndPay(ride2);
            System.out.println("Payment status: " + pay2 + " | Wallet remaining: " + world.arun.getWalletBalance());
            System.out.println(ride2.timelineAsText());
            System.out.println(ride2.getReceipt());
            completedRides.add(ride2);
        } catch (RideHailingException e) {
            System.out.println("  Business error in Scenario 2: " + e.getMessage());
        }

        // ------------------------------------------------------------------
        // SCENARIO 3: Rejections - long trip nearest captain rejects, next accepts
        // ------------------------------------------------------------------
        clock.advanceTo(LocalDateTime.of(2026, 3, 15, 10, 10));
        printHeader("SCENARIO 3: Captain Rejection (Preferred Trip Length) at " + clock.formattedNow());
        try {
            Ride ride3 = rideService.bookRide(world.priya, ChennaiPlaces.T_NAGAR, ChennaiPlaces.TAMBARAM,
                    VehicleType.CAB_ECONOMY, 1, PaymentMethod.UPI);
            List<String> offerLog3 = new ArrayList<>();
            rideService.dispatchRide(ride3, offerLog3);
            System.out.println("Offer Log:");
            offerLog3.forEach(line -> System.out.println("  " + line));

            clock.advanceTo(ride3.getExpectedArrivalAt());
            rideService.markCaptainArrived(ride3);
            clock.advanceMinutes(2);
            rideService.startRide(ride3, ride3.revealOtpTo(world.priya));
            clock.advanceTo(ride3.getExpectedDropAt());
            rideService.completeAndPay(ride3);
            System.out.println("Ride " + ride3.getId() + " completed by "
                    + ride3.getCaptain().getId() + " (" + ride3.getCaptain().getName() + "), total "
                    + ride3.getReceipt().getTotal());
            completedRides.add(ride3);
        } catch (RideHailingException e) {
            System.out.println("  Business error in Scenario 3: " + e.getMessage());
        }

        // ------------------------------------------------------------------
        // SCENARIO 4: Late cancellation (4 min after assignment) -> fee on next ride
        // ------------------------------------------------------------------
        clock.advanceTo(LocalDateTime.of(2026, 3, 15, 11, 30));
        printHeader("SCENARIO 4: Late Cancellation & Carried-Forward Fee at " + clock.formattedNow());
        try {
            Ride cancelledRide = rideService.bookRide(world.priya, ChennaiPlaces.TAMBARAM,
                    ChennaiPlaces.CHROMEPET, VehicleType.CAB_ECONOMY, 1, PaymentMethod.UPI);
            rideService.dispatchRide(cancelledRide, new ArrayList<>());
            clock.advanceMinutes(4); // 4 minutes after assignment (> 2 min free window)
            Money lateFee = rideService.cancelRide(
                    cancelledRide, CancellationReason.CUSTOMER_CHANGED_PLANS, CancellationReason.Party.CUSTOMER);
            System.out.println("Cancelled " + cancelledRide.getId() + " after 4 min -> Late fee stored: " + lateFee);
            System.out.println("Priya's pending fees: " + world.priya.getOutstandingFees());

            // Next ride carries the ₹30 late-cancel fee
            clock.advanceMinutes(5);
            Ride nextRide4 = rideService.bookRide(world.priya, ChennaiPlaces.TAMBARAM,
                    ChennaiPlaces.GUINDY, VehicleType.CAB_ECONOMY, 1, PaymentMethod.UPI);
            rideService.dispatchRide(nextRide4, new ArrayList<>());
            clock.advanceTo(nextRide4.getExpectedArrivalAt());
            rideService.markCaptainArrived(nextRide4);
            clock.advanceMinutes(1);
            rideService.startRide(nextRide4, nextRide4.revealOtpTo(world.priya));
            clock.advanceTo(nextRide4.getExpectedDropAt());
            rideService.completeAndPay(nextRide4);
            System.out.println("Next ride receipt showing carried-forward previous fee:");
            System.out.println(nextRide4.getReceipt());
            completedRides.add(nextRide4);
        } catch (RideHailingException e) {
            System.out.println("  Business error in Scenario 4: " + e.getMessage());
        }

        // ------------------------------------------------------------------
        // SCENARIO 5: No-show (captain waits 5 minutes and cancels)
        // ------------------------------------------------------------------
        clock.advanceTo(LocalDateTime.of(2026, 3, 15, 12, 30));
        printHeader("SCENARIO 5: Customer No-Show at " + clock.formattedNow());
        try {
            Ride noShowRide = rideService.bookRide(world.karthik, ChennaiPlaces.ANNA_NAGAR,
                    ChennaiPlaces.KOYAMBEDU, VehicleType.AUTO, 1, PaymentMethod.WALLET);
            rideService.dispatchRide(noShowRide, new ArrayList<>());
            clock.advanceTo(noShowRide.getExpectedArrivalAt());
            rideService.markCaptainArrived(noShowRide);
            clock.advanceMinutes(5);
            Money noShowFee = rideService.cancelRide(
                    noShowRide, CancellationReason.CUSTOMER_NO_SHOW, CancellationReason.Party.CAPTAIN);
            System.out.println("No-show cancellation on " + noShowRide.getId() + " -> Fee: " + noShowFee);
            System.out.println("Karthik's carried-forward outstanding fees: " + world.karthik.getOutstandingFees());
        } catch (RideHailingException e) {
            System.out.println("  Business error in Scenario 5: " + e.getMessage());
        }

        // ------------------------------------------------------------------
        // SCENARIO 6: Wrong OTP twice then right; separate ride 3 wrong OTPs
        // ------------------------------------------------------------------
        clock.advanceTo(LocalDateTime.of(2026, 3, 15, 13, 15));
        printHeader("SCENARIO 6: OTP Verification & 3-Wrong-OTP Auto-Cancel at " + clock.formattedNow());
        try {
            Ride otpGoodRide = rideService.bookRide(world.karthik, ChennaiPlaces.ANNA_NAGAR,
                    ChennaiPlaces.EGMORE, VehicleType.BIKE, 1, PaymentMethod.WALLET);
            rideService.dispatchRide(otpGoodRide, new ArrayList<>());
            clock.advanceTo(otpGoodRide.getExpectedArrivalAt());
            rideService.markCaptainArrived(otpGoodRide);
            String rightOtp = otpGoodRide.revealOtpTo(world.karthik);
            for (int attempt = 1; attempt <= 2; attempt++) {
                try {
                    rideService.startRide(otpGoodRide, "0000".equals(rightOtp) ? "9999" : "0000");
                } catch (InvalidOtpException e) {
                    System.out.println("  Attempt " + attempt + " caught cleanly: " + e.getMessage());
                }
            }
            rideService.startRide(otpGoodRide, rightOtp);
            System.out.println("  Attempt 3 with valid OTP succeeded! Status: " + otpGoodRide.getStatus());
            clock.advanceTo(otpGoodRide.getExpectedDropAt());
            rideService.completeAndPay(otpGoodRide);
            System.out.println("  Completed ride " + otpGoodRide.getId()
                    + " (carried Karthik's ₹30 no-show fee to Velu Auto). Total: "
                    + otpGoodRide.getReceipt().getTotal());
            completedRides.add(otpGoodRide);

            // Separate ride with 3 wrong OTPs (auto-cancelled, fee ₹0)
            clock.advanceMinutes(10);
            world.arun.updateLocation(ChennaiPlaces.EGMORE);
            Ride otpFailRide = rideService.bookRide(world.arun, ChennaiPlaces.EGMORE,
                    ChennaiPlaces.ADYAR, VehicleType.BIKE, 1, PaymentMethod.UPI);
            // Bring muruganBike closer or dispatch if within 7.5km (Egmore <-> Egmore is 0 km!)
            rideService.dispatchRide(otpFailRide, new ArrayList<>());
            clock.advanceTo(otpFailRide.getExpectedArrivalAt());
            rideService.markCaptainArrived(otpFailRide);
            String actualOtp = otpFailRide.revealOtpTo(world.arun);
            String badOtp = "1111".equals(actualOtp) ? "2222" : "1111";
            for (int attempt = 1; attempt <= 3; attempt++) {
                try {
                    rideService.startRide(otpFailRide, badOtp);
                } catch (InvalidOtpException e) {
                    System.out.println("  Separate ride attempt " + attempt + ": " + e.getMessage());
                }
            }
            System.out.println("  Separate ride final status: " + otpFailRide.getStatus()
                    + ", reason: " + otpFailRide.getCancellationReason()
                    + ", fee: " + otpFailRide.getCancellationFee());
        } catch (RideHailingException e) {
            System.out.println("  Business error in Scenario 6: " + e.getMessage());
        }

        // ------------------------------------------------------------------
        // SCENARIO 7: Change destination mid-trip & End early on another ride
        // ------------------------------------------------------------------
        clock.advanceTo(LocalDateTime.of(2026, 3, 15, 14, 30));
        printHeader("SCENARIO 7: Change Destination Mid-Trip & End Early at " + clock.formattedNow());
        try {
            Ride divyaRide1 = rideService.bookRide(world.divya, ChennaiPlaces.VELACHERY,
                    ChennaiPlaces.SHOLINGANALLUR, VehicleType.CAB_PREMIUM, 3, PaymentMethod.WALLET);
            rideService.dispatchRide(divyaRide1, new ArrayList<>());
            clock.advanceTo(divyaRide1.getExpectedArrivalAt());
            rideService.markCaptainArrived(divyaRide1);
            rideService.startRide(divyaRide1, divyaRide1.revealOtpTo(world.divya));

            clock.advanceMinutes(7); // mid-trip
            rideService.changeDestination(divyaRide1, ChennaiPlaces.PERUNGUDI);
            System.out.println("  Changed destination mid-trip to Perungudi.");
            clock.advanceTo(divyaRide1.getExpectedDropAt());
            rideService.completeAndPay(divyaRide1);
            System.out.println(divyaRide1.timelineAsText());
            System.out.println(divyaRide1.getReceipt());
            completedRides.add(divyaRide1);

            // Second ride: End early
            clock.advanceMinutes(10);
            Ride divyaRide2 = rideService.bookRide(world.divya, ChennaiPlaces.PERUNGUDI,
                    ChennaiPlaces.EGMORE, VehicleType.CAB_PREMIUM, 2, PaymentMethod.UPI);
            rideService.dispatchRide(divyaRide2, new ArrayList<>());
            clock.advanceTo(divyaRide2.getExpectedArrivalAt());
            rideService.markCaptainArrived(divyaRide2);
            rideService.startRide(divyaRide2, divyaRide2.revealOtpTo(world.divya));

            clock.advanceMinutes(8);
            rideService.endRideEarly(divyaRide2);
            rideService.completeAndPay(divyaRide2);
            System.out.println("  Ended early! Actual distance billed: "
                    + String.format(Locale.US, "%.2f km (vs planned %.2f km), total %s",
                            divyaRide2.actualDistanceKm(),
                            divyaRide2.getRequest().getEstimatedDistanceKm(),
                            divyaRide2.getReceipt().getTotal()));
            completedRides.add(divyaRide2);
        } catch (RideHailingException e) {
            System.out.println("  Business error in Scenario 7: " + e.getMessage());
        }

        // ------------------------------------------------------------------
        // SCENARIO 8: UPI failure during bank outage -> PAYMENT_PENDING -> booking refused -> retry Cash
        // ------------------------------------------------------------------
        clock.advanceTo(LocalDateTime.of(2026, 3, 15, 17, 15)); // Peak hour + okhdfcbank outage
        printHeader("SCENARIO 8: UPI Bank Outage -> PAYMENT_PENDING -> Retry Cash at " + clock.formattedNow());
        try {
            // Move a CabEconomy near Divya's current position so matching succeeds
            Location divyaLoc = world.divya.getLocation();
            Ride outageRide = rideService.bookRide(world.divya, divyaLoc,
                    ChennaiPlaces.ADYAR, VehicleType.CAB_ECONOMY, 1, PaymentMethod.UPI);
            // Ensure raviCabEco is reachable if needed
            if (!world.raviCabEco.getLocation().isWithinKm(divyaLoc, 7.5)) {
                world.raviCabEco.goOffline();
                world.raviCabEco.goOnline(ChennaiPlaces.GUINDY, clock.now());
            }
            rideService.dispatchRide(outageRide, new ArrayList<>());
            clock.advanceTo(outageRide.getExpectedArrivalAt());
            rideService.markCaptainArrived(outageRide);
            rideService.startRide(outageRide, outageRide.revealOtpTo(world.divya));
            clock.advanceTo(outageRide.getExpectedDropAt());

            PaymentStatus firstAttempt = rideService.completeAndPay(outageRide);
            System.out.println("  First UPI attempt result: " + firstAttempt
                    + " | Ride status: " + outageRide.getStatus());

            // Try booking another ride while PAYMENT_PENDING -> refused!
            try {
                rideService.bookRide(world.divya, ChennaiPlaces.ADYAR, ChennaiPlaces.MYLAPORE,
                        VehicleType.AUTO, 1, PaymentMethod.CASH);
            } catch (RideHailingException blocked) {
                System.out.println("  New booking refused as expected: " + blocked.getMessage());
            }

            // Retry with Cash -> succeeds
            PaymentStatus retryResult = rideService.retryPayment(outageRide, PaymentMethod.CASH);
            System.out.println("  Retry with Cash result: " + retryResult
                    + " | Ride status: " + outageRide.getStatus());
            completedRides.add(outageRide);
        } catch (RideHailingException e) {
            System.out.println("  Business error in Scenario 8: " + e.getMessage());
        }

        // ------------------------------------------------------------------
        // SCENARIO 9: Cash dues - captain crosses ₹500 dues and is skipped next cash ride
        // ------------------------------------------------------------------
        clock.advanceTo(LocalDateTime.of(2026, 3, 15, 18, 30));
        printHeader("SCENARIO 9: Cash Dues > ₹500 & Skip on Next Cash Ride at " + clock.formattedNow());
        try {
            // Move veluAuto away temporarily or position Karthik at Egmore where Pandi (₹450 dues) is nearest
            world.karthik.updateLocation(ChennaiPlaces.EGMORE);
            world.veluAuto.goOffline(); // temporarily offline so Pandi (₹450 dues) takes this cash ride
            Ride cashRide1 = rideService.bookRide(world.karthik, ChennaiPlaces.EGMORE,
                    ChennaiPlaces.T_NAGAR, VehicleType.AUTO, 2, PaymentMethod.CASH);
            List<String> log9a = new ArrayList<>();
            rideService.dispatchRide(cashRide1, log9a);
            System.out.println("  Cash Ride 1 dispatch log (note Bala ₹540 already skipped!):");
            log9a.forEach(s -> System.out.println("    " + s));

            clock.advanceTo(cashRide1.getExpectedArrivalAt());
            rideService.markCaptainArrived(cashRide1);
            rideService.startRide(cashRide1, cashRide1.revealOtpTo(world.karthik));
            clock.advanceTo(cashRide1.getExpectedDropAt());
            rideService.completeAndPay(cashRide1);
            System.out.println("  Pandi dues after collecting cash: " + world.pandiAutoHighDuesFlagged.getDuesOwed()
                    + " (blocked for cash? " + world.pandiAutoHighDuesFlagged.isBlockedForCash() + ")");
            completedRides.add(cashRide1);

            // Bring Velu Auto online at T. Nagar and try next Cash ride from T. Nagar
            world.veluAuto.goOnline(ChennaiPlaces.T_NAGAR, clock.now());
            clock.advanceMinutes(5);
            Ride cashRide2 = rideService.bookRide(world.karthik, ChennaiPlaces.T_NAGAR,
                    ChennaiPlaces.MYLAPORE, VehicleType.AUTO, 1, PaymentMethod.CASH);
            List<String> log9b = new ArrayList<>();
            rideService.dispatchRide(cashRide2, log9b);
            System.out.println("  Cash Ride 2 dispatch log (Pandi now > ₹500 and skipped!):");
            log9b.forEach(s -> System.out.println("    " + s));
            clock.advanceTo(cashRide2.getExpectedArrivalAt());
            rideService.markCaptainArrived(cashRide2);
            rideService.startRide(cashRide2, cashRide2.revealOtpTo(world.karthik));
            clock.advanceTo(cashRide2.getExpectedDropAt());
            rideService.completeAndPay(cashRide2);
            completedRides.add(cashRide2);
        } catch (RideHailingException e) {
            System.out.println("  Business error in Scenario 9: " + e.getMessage());
        }

        // ------------------------------------------------------------------
        // SCENARIO 10: Night ride at 11:30 PM with FIRSTRIDE coupon
        // ------------------------------------------------------------------
        clock.advanceTo(LocalDateTime.of(2026, 3, 15, 23, 30));
        printHeader("SCENARIO 10: Night Ride (11:30 PM) with FIRSTRIDE Coupon at " + clock.formattedNow());
        try {
            world.divya.updateLocation(ChennaiPlaces.ADYAR);
            Ride nightRide = rideService.bookRide(world.divya, ChennaiPlaces.ADYAR,
                    ChennaiPlaces.EGMORE, VehicleType.CAB_ECONOMY, 1, PaymentMethod.WALLET, "FIRSTRIDE");
            rideService.dispatchRide(nightRide, new ArrayList<>());
            clock.advanceTo(nightRide.getExpectedArrivalAt());
            rideService.markCaptainArrived(nightRide);
            clock.advanceMinutes(4); // 4 min wait -> ₹1 waiting charge
            rideService.startRide(nightRide, nightRide.revealOtpTo(world.divya));
            clock.advanceTo(nightRide.getExpectedDropAt());
            rideService.completeAndPay(nightRide);
            System.out.println(nightRide.getReceipt());
            completedRides.add(nightRide);
        } catch (RideHailingException e) {
            System.out.println("  Business error in Scenario 10: " + e.getMessage());
        }

        // ------------------------------------------------------------------
        // SCENARIO 11: Ratings for every completed ride, leaderboard & flagged captains
        // ------------------------------------------------------------------
        clock.advanceTo(LocalDateTime.of(2026, 3, 15, 23, 55));
        printHeader("SCENARIO 11: Ratings, Captain Leaderboard & Flagged Captains");
        for (int i = 0; i < completedRides.size(); i++) {
            Ride r = completedRides.get(i);
            int captainStars = r.getCaptain().equals(world.pandiAutoHighDuesFlagged) ? 3 : (i % 2 == 0 ? 5 : 4);
            int customerStars = 5;
            try {
                ratingService.rateCaptain(r, captainStars);
                ratingService.rateCustomer(r, customerStars);
                System.out.println("  Rated " + r.getId() + ": Captain " + r.getCaptain().getId()
                        + " <- " + captainStars + "*, Customer " + r.getRequest().getCustomer().getId()
                        + " <- " + customerStars + "*");
            } catch (RideHailingException e) {
                System.out.println("  Rating error for " + r.getId() + ": " + e.getMessage());
            }
        }

        System.out.println("\nCaptain Leaderboard:");
        int rank = 1;
        for (Captain c : ratingService.leaderboard(captainService.getAllCaptains())) {
            System.out.printf(Locale.US, "  #%d %-8s %-10s | Avg: %.2f (%d ratings) | Acceptance: %.1f%% | Status: %s%n",
                    rank++, c.getId(), c.getName(), c.getAverageRating(), c.getRatingCount(),
                    c.getAcceptanceRate(), c.getStatus());
        }

        System.out.println("\nFlagged Captains (avg < 4.0 with >= 5 ratings):");
        List<Captain> flagged = ratingService.flaggedCaptains(captainService.getAllCaptains());
        if (flagged.isEmpty()) {
            System.out.println("  (none)");
        } else {
            for (Captain c : flagged) {
                System.out.printf(Locale.US, "  FLAGGED: %s (%s) - avg %.2f across %d ratings%n",
                        c.getId(), c.getName(), c.getAverageRating(), c.getRatingCount());
            }
        }

        // ------------------------------------------------------------------
        // SCENARIO 12: End-of-day earnings report & balanced books
        // ------------------------------------------------------------------
        clock.advanceTo(LocalDateTime.of(2026, 3, 15, 23, 59));
        printHeader("SCENARIO 12: End-of-Day Earnings Report at " + clock.formattedNow());
        System.out.println(earningsService.formatEndOfDayReport(captainService.getAllCaptains()));
        System.out.println("\nSample Notification Audit (Arun):");
        notificationLog.printForUser(world.arun);
    }

    /**
     * Optional bonus interactive console menu using the exact same services.
     */
    private static void runInteractiveMode() {
        SimulatedClock clock = new SimulatedClock(DAY_START);
        Random random = new Random(RANDOM_SEED);
        CustomerService customerService = new CustomerService();
        CaptainService captainService = new CaptainService();
        FareService fareService = new FareService();
        MatchingService matchingService = new MatchingService();
        EarningsService earningsService = new EarningsService();
        PaymentService paymentService = new PaymentService(random, earningsService);
        RatingService ratingService = new RatingService();
        NotificationLog log = new NotificationLog();
        RideService rideService = new RideService(
                customerService, captainService, fareService, matchingService,
                paymentService, clock, random,
                List.of(new PushNotifier(log), new SmsNotifier(log), new WhatsAppNotifier(log)));
        ChennaiWorld world = ChennaiWorld.seed(customerService, captainService, clock.now());

        Scanner scanner = new Scanner(System.in);
        boolean running = true;
        while (running) {
            System.out.println("\n=== CHENNAI RIDE APP (INTERACTIVE) | Clock: " + clock.formattedNow() + " ===");
            System.out.println("1. Customer: Fare Estimates (Egmore -> Tambaram)");
            System.out.println("2. Customer: Book & Complete Quick Ride (Arun, Egmore -> Tambaram, Wallet)");
            System.out.println("3. Operations: Captain Leaderboard & Earnings Report");
            System.out.println("4. Clock: Advance +15 minutes");
            System.out.println("0. Exit");
            System.out.print("Choose option: ");
            String choice = scanner.nextLine().trim();
            try {
                switch (choice) {
                    case "1" -> {
                        for (FareEstimate est : rideService.showAllFareEstimates(
                                ChennaiPlaces.EGMORE, ChennaiPlaces.TAMBARAM)) {
                            System.out.println("  " + est);
                        }
                    }
                    case "2" -> {
                        Ride ride = rideService.bookRide(world.arun, ChennaiPlaces.EGMORE,
                                ChennaiPlaces.TAMBARAM, VehicleType.CAB_ECONOMY, 1, PaymentMethod.WALLET);
                        rideService.dispatchRide(ride, new ArrayList<>());
                        clock.advanceTo(ride.getExpectedArrivalAt());
                        rideService.markCaptainArrived(ride);
                        rideService.startRide(ride, ride.revealOtpTo(world.arun));
                        clock.advanceTo(ride.getExpectedDropAt());
                        rideService.completeAndPay(ride);
                        ratingService.rateCaptain(ride, 5);
                        System.out.println(ride.getReceipt());
                    }
                    case "3" -> {
                        System.out.println(earningsService.formatEndOfDayReport(captainService.getAllCaptains()));
                    }
                    case "4" -> {
                        clock.advanceMinutes(15);
                        System.out.println("Clock advanced to " + clock.formattedNow());
                    }
                    case "0" -> running = false;
                    default -> System.out.println("Invalid option.");
                }
            } catch (RideHailingException e) {
                System.out.println("Business failure: " + e.getMessage());
            }
        }
    }

    private static void printHeader(String title) {
        System.out.println("\n======================================================================");
        System.out.println(title);
        System.out.println("======================================================================");
    }
}
