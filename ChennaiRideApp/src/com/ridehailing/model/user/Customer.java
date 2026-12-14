package com.ridehailing.model.user;

import com.ridehailing.exception.InsufficientWalletBalanceException;
import com.ridehailing.model.common.Location;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.ride.OutstandingFee;
import com.ridehailing.model.ride.Ride;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Customer domain entity with UPI ID, wallet balance, ride history,
 * outstanding cancellation/no-show fees, and coupon usage tracking.
 */
public class Customer extends User {

    private static final Money MAX_TOP_UP = Money.of(10000);
    private static int idCounter = 1001;

    private final String upiId;
    private Money walletBalance;
    private final List<Ride> rideHistory = new ArrayList<>();
    private final List<OutstandingFee> outstandingFees = new ArrayList<>();
    private final Set<String> usedCoupons = new HashSet<>();

    public Customer(String name, String phone, String upiId, Location location) {
        this(name, phone, upiId, location, Money.ZERO);
    }

    public Customer(String name, String phone, String upiId, Location location, Money initialWalletBalance) {
        super(nextId(), name, phone, location);
        if (upiId == null || upiId.isBlank() || !upiId.contains("@")) {
            throw new IllegalArgumentException("UPI ID must contain '@': " + upiId);
        }
        if (initialWalletBalance == null) {
            throw new IllegalArgumentException("Initial wallet balance cannot be null");
        }
        this.upiId = upiId.trim();
        this.walletBalance = initialWalletBalance;
    }

    private static String nextId() {
        return "CUS-" + (idCounter++);
    }

    @Override
    public String getRole() {
        return "Customer";
    }

    public String getUpiId() {
        return upiId;
    }

    public Money getWalletBalance() {
        return walletBalance;
    }

    public void topUpWallet(Money amount) {
        if (amount == null || !amount.isGreaterThan(Money.ZERO)) {
            throw new IllegalArgumentException("Wallet top-up must be positive: " + amount);
        }
        if (amount.isGreaterThan(MAX_TOP_UP)) {
            throw new IllegalArgumentException("Wallet top-up cannot exceed " + MAX_TOP_UP + ": " + amount);
        }
        this.walletBalance = this.walletBalance.plus(amount);
    }

    /**
     * All-or-nothing wallet debit; throws InsufficientWalletBalanceException without modifying balance.
     */
    public void debitWallet(Money amount) throws InsufficientWalletBalanceException {
        Objects.requireNonNull(amount, "Debit amount cannot be null");
        if (this.walletBalance.isLessThan(amount)) {
            throw new InsufficientWalletBalanceException(this.walletBalance, amount);
        }
        this.walletBalance = this.walletBalance.minus(amount);
    }

    public List<Ride> getRideHistory() {
        return Collections.unmodifiableList(rideHistory);
    }

    public void addRideToHistory(Ride ride) {
        Objects.requireNonNull(ride, "Ride cannot be null");
        if (!rideHistory.contains(ride)) {
            rideHistory.add(ride);
        }
    }

    public List<OutstandingFee> getOutstandingFees() {
        return Collections.unmodifiableList(outstandingFees);
    }

    public Money getTotalOutstandingFees() {
        Money sum = Money.ZERO;
        for (OutstandingFee fee : outstandingFees) {
            sum = sum.plus(fee.getAmount());
        }
        return sum;
    }

    public void addOutstandingFee(OutstandingFee fee) {
        Objects.requireNonNull(fee, "OutstandingFee cannot be null");
        outstandingFees.add(fee);
    }

    public List<OutstandingFee> consumeOutstandingFees() {
        List<OutstandingFee> settled = new ArrayList<>(outstandingFees);
        outstandingFees.clear();
        return Collections.unmodifiableList(settled);
    }

    public boolean hasUsedCoupon(String couponCode) {
        if (couponCode == null || couponCode.isBlank()) {
            return false;
        }
        return usedCoupons.contains(couponCode.trim().toUpperCase(java.util.Locale.ROOT));
    }

    public void markCouponUsed(String couponCode) {
        if (couponCode != null && !couponCode.isBlank()) {
            usedCoupons.add(couponCode.trim().toUpperCase(java.util.Locale.ROOT));
        }
    }

    public Set<String> getUsedCoupons() {
        return Collections.unmodifiableSet(usedCoupons);
    }

    public void updateLocation(Location newLocation) {
        moveTo(newLocation);
    }
}
