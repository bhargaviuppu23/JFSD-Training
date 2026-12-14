package com.ridehailing.service;

import com.ridehailing.model.common.Money;
import com.ridehailing.model.payment.PaymentMethod;
import com.ridehailing.model.ride.FareReceipt;
import com.ridehailing.model.ride.OutstandingFee;
import com.ridehailing.model.ride.Ride;
import com.ridehailing.model.user.Captain;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Tracks per-captain daily earnings and platform totals, ensuring double-entry balance to the paisa.
 */
public class EarningsService {

    /**
     * Per-captain, per-day earnings ledger.
     */
    public static class DayEarnings {

        private final String captainId;
        private final String captainName;
        private int ridesCompleted;
        private Money rideEarnings = Money.ZERO;
        private Money feeEarnings = Money.ZERO;
        private Money cashCollected = Money.ZERO;
        private Money duesAdded = Money.ZERO;
        private Money duesSettled = Money.ZERO;

        public DayEarnings(String captainId, String captainName) {
            this.captainId = Objects.requireNonNull(captainId);
            this.captainName = Objects.requireNonNull(captainName);
        }

        private void creditRide(Money amount) {
            this.ridesCompleted++;
            this.rideEarnings = this.rideEarnings.plus(amount);
        }

        private void creditFee(Money amount) {
            this.feeEarnings = this.feeEarnings.plus(amount);
        }

        private void recordCashAndDues(Money cash, Money dues) {
            this.cashCollected = this.cashCollected.plus(cash);
            this.duesAdded = this.duesAdded.plus(dues);
        }

        private void recordDuesSettled(Money settled) {
            this.duesSettled = this.duesSettled.plus(settled);
        }

        public String getCaptainId() {
            return captainId;
        }

        public String getCaptainName() {
            return captainName;
        }

        public int getRidesCompleted() {
            return ridesCompleted;
        }

        public Money getRideEarnings() {
            return rideEarnings;
        }

        public Money getFeeEarnings() {
            return feeEarnings;
        }

        public Money getTotalEarnings() {
            return rideEarnings.plus(feeEarnings);
        }

        public Money getCashCollected() {
            return cashCollected;
        }

        public Money getDuesAdded() {
            return duesAdded;
        }

        public Money getDuesSettled() {
            return duesSettled;
        }
    }

    private final Map<String, DayEarnings> earningsByCaptain = new LinkedHashMap<>();

    private Money totalPaidByCustomers = Money.ZERO;
    private Money totalCashCollected = Money.ZERO;
    private Money totalDigitalCollected = Money.ZERO;
    private Money totalCaptainEarnings = Money.ZERO;
    private Money totalPlatformCommission = Money.ZERO;
    private Money totalGst = Money.ZERO;

    private DayEarnings getOrCreate(Captain captain) {
        return earningsByCaptain.computeIfAbsent(
                captain.getId(),
                id -> new DayEarnings(captain.getId(), captain.getName())
        );
    }

    public void recordPaidRide(Ride ride, PaymentMethod method) {
        Objects.requireNonNull(ride, "Ride cannot be null");
        Objects.requireNonNull(method, "PaymentMethod cannot be null");
        FareReceipt receipt = Objects.requireNonNull(ride.getReceipt(), "Ride receipt cannot be null");
        Captain rideCaptain = Objects.requireNonNull(ride.getCaptain(), "Ride captain cannot be null");

        Money netRideAmount = receipt.getTripFare().minus(receipt.getCouponDiscount());
        Money rideCommission = netRideAmount.percent(FareService.COMMISSION_PERCENT);
        Money rideCaptainShare = netRideAmount.minus(rideCommission);

        getOrCreate(rideCaptain).creditRide(rideCaptainShare);
        totalCaptainEarnings = totalCaptainEarnings.plus(rideCaptainShare);
        totalPlatformCommission = totalPlatformCommission.plus(rideCommission);

        Money sameCaptainFeeShare = Money.ZERO;
        for (OutstandingFee fee : receipt.getPreviousFeeItems()) {
            Money feeCommission = fee.getAmount().percent(FareService.COMMISSION_PERCENT);
            Money feeCaptainShare = fee.getAmount().minus(feeCommission);

            Captain owedCaptain = fee.getOwedToCaptain();
            getOrCreate(owedCaptain).creditFee(feeCaptainShare);
            totalCaptainEarnings = totalCaptainEarnings.plus(feeCaptainShare);
            totalPlatformCommission = totalPlatformCommission.plus(feeCommission);

            if (owedCaptain.equals(rideCaptain)) {
                sameCaptainFeeShare = sameCaptainFeeShare.plus(feeCaptainShare);
            }
        }

        totalGst = totalGst.plus(receipt.getGst());
        totalPaidByCustomers = totalPaidByCustomers.plus(receipt.getTotal());

        if (method == PaymentMethod.CASH) {
            totalCashCollected = totalCashCollected.plus(receipt.getTotal());
            Money duesForRide = receipt.getTotal().minus(rideCaptainShare).minus(sameCaptainFeeShare);
            rideCaptain.addDues(duesForRide);
            getOrCreate(rideCaptain).recordCashAndDues(receipt.getTotal(), duesForRide);
        } else {
            totalDigitalCollected = totalDigitalCollected.plus(receipt.getTotal());
        }
    }

    public Money settleCaptainDues(Captain captain) {
        Objects.requireNonNull(captain, "Captain cannot be null");
        Money settled = captain.settleDues();
        getOrCreate(captain).recordDuesSettled(settled);
        return settled;
    }

    public boolean isBalanced() {
        Money allocated = totalCaptainEarnings.plus(totalPlatformCommission).plus(totalGst);
        Money collected = totalCashCollected.plus(totalDigitalCollected);
        return totalPaidByCustomers.equals(allocated) && totalPaidByCustomers.equals(collected);
    }

    public Map<String, DayEarnings> getEarningsByCaptain() {
        return Collections.unmodifiableMap(earningsByCaptain);
    }

    public Money getTotalPaidByCustomers() {
        return totalPaidByCustomers;
    }

    public Money getTotalCashCollected() {
        return totalCashCollected;
    }

    public Money getTotalDigitalCollected() {
        return totalDigitalCollected;
    }

    public Money getTotalCaptainEarnings() {
        return totalCaptainEarnings;
    }

    public Money getTotalPlatformCommission() {
        return totalPlatformCommission;
    }

    public Money getTotalGst() {
        return totalGst;
    }

    public String formatEndOfDayReport(java.util.List<Captain> allCaptains) {
        StringBuilder sb = new StringBuilder();
        sb.append("================ END-OF-DAY EARNINGS REPORT ================\n");
        sb.append("Per-Captain Earnings:\n");
        for (Captain captain : allCaptains) {
            DayEarnings de = earningsByCaptain.getOrDefault(
                    captain.getId(), new DayEarnings(captain.getId(), captain.getName()));
            sb.append(String.format(java.util.Locale.US,
                    "  %-8s %-14s | Rides: %d | Ride Earn: %-9s | Fee Earn: %-8s | Total: %-9s | Cash: %-9s | Open Dues: %s%n",
                    captain.getId(), captain.getName(), de.getRidesCompleted(),
                    de.getRideEarnings(), de.getFeeEarnings(), de.getTotalEarnings(),
                    de.getCashCollected(), captain.getDuesOwed()));
        }
        sb.append("\nPlatform Totals:\n");
        sb.append("  Paid by customers    : ").append(totalPaidByCustomers).append('\n');
        sb.append("  Cash collected       : ").append(totalCashCollected).append('\n');
        sb.append("  Digital collected    : ").append(totalDigitalCollected).append('\n');
        sb.append("  Captain earnings     : ").append(totalCaptainEarnings).append('\n');
        sb.append("  Platform commission  : ").append(totalPlatformCommission).append('\n');
        sb.append("  GST (Govt)           : ").append(totalGst).append('\n');
        sb.append("  Books balanced       : ").append(isBalanced() ? "YES" : "NO").append('\n');
        sb.append("============================================================");
        return sb.toString();
    }
}
