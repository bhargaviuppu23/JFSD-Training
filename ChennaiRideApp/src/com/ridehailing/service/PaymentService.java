package com.ridehailing.service;

import com.ridehailing.exception.InvalidRideStatusException;
import com.ridehailing.exception.RideHailingException;
import com.ridehailing.model.payment.CashPayment;
import com.ridehailing.model.payment.Payable;
import com.ridehailing.model.payment.PaymentMethod;
import com.ridehailing.model.payment.PaymentStatus;
import com.ridehailing.model.payment.UpiPayment;
import com.ridehailing.model.payment.WalletPayment;
import com.ridehailing.model.ride.Ride;
import com.ridehailing.model.ride.RideStatus;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Random;

/**
 * Processes payments using dynamic dispatch via {@link Payable#pay(com.ridehailing.model.common.Money)}
 * without ever using instanceof to inspect concrete payment implementations.
 */
public class PaymentService {

    private static final class BankOutageWindow {
        private final String bankHandle;
        private final LocalDateTime start;
        private final LocalDateTime end;

        private BankOutageWindow(String bankHandle, LocalDateTime start, LocalDateTime end) {
            this.bankHandle = bankHandle.toLowerCase(Locale.ROOT);
            this.start = start;
            this.end = end;
        }

        private boolean matches(String upiId, LocalDateTime at) {
            int idx = upiId.indexOf('@');
            if (idx < 0) {
                return false;
            }
            String handle = upiId.substring(idx + 1).toLowerCase(Locale.ROOT);
            return handle.equals(bankHandle) && !at.isBefore(start) && !at.isAfter(end);
        }
    }

    private final Random random;
    private final EarningsService earningsService;
    private final List<BankOutageWindow> bankOutages = new ArrayList<>();

    public PaymentService(Random random, EarningsService earningsService) {
        this.random = Objects.requireNonNull(random, "Random cannot be null");
        this.earningsService = Objects.requireNonNull(earningsService, "EarningsService cannot be null");
    }

    public void addBankOutage(String bankHandle, LocalDateTime start, LocalDateTime end) {
        Objects.requireNonNull(bankHandle, "Bank handle cannot be null");
        Objects.requireNonNull(start, "Start time cannot be null");
        Objects.requireNonNull(end, "End time cannot be null");
        bankOutages.add(new BankOutageWindow(bankHandle, start, end));
    }

    public void clearBankOutages() {
        bankOutages.clear();
    }

    public boolean isBankInOutage(String upiId, LocalDateTime at) {
        for (BankOutageWindow window : bankOutages) {
            if (window.matches(upiId, at)) {
                return true;
            }
        }
        return false;
    }

    public Payable createPayable(Ride ride, PaymentMethod method, LocalDateTime at) {
        Objects.requireNonNull(ride, "Ride cannot be null");
        Objects.requireNonNull(method, "PaymentMethod cannot be null");
        Objects.requireNonNull(at, "Time cannot be null");

        return switch (method) {
            case CASH -> new CashPayment(ride.getCaptain());
            case WALLET -> new WalletPayment(ride.getRequest().getCustomer());
            case UPI -> new UpiPayment(
                    ride.getRequest().getCustomer().getUpiId(),
                    isBankInOutage(ride.getRequest().getCustomer().getUpiId(), at),
                    random
            );
        };
    }

    /**
     * Executes payment via dynamic method dispatch: payable.pay(amount).
     * Never uses instanceof on Payable.
     */
    public PaymentStatus processPayment(Ride ride, Payable payable, LocalDateTime at)
            throws RideHailingException {
        Objects.requireNonNull(ride, "Ride cannot be null");
        Objects.requireNonNull(payable, "Payable cannot be null");
        Objects.requireNonNull(at, "Payment time cannot be null");

        if (ride.getStatus() != RideStatus.IN_PROGRESS && ride.getStatus() != RideStatus.PAYMENT_PENDING) {
            throw new InvalidRideStatusException(
                    "Ride " + ride.getId() + " cannot be paid in status " + ride.getStatus());
        }
        if (ride.getReceipt() == null) {
            throw new InvalidRideStatusException("Ride " + ride.getId() + " has no FareReceipt");
        }

        try {
            PaymentStatus result = payable.pay(ride.getReceipt().getTotal());
            if (result == PaymentStatus.SUCCESS) {
                ride.complete(payable.method(), at);
                if (ride.getReceipt().getCouponDiscount().isGreaterThan(
                        com.ridehailing.model.common.Money.ZERO)) {
                    ride.getRequest().getCustomer().markCouponUsed(ride.getReceipt().getCouponCode());
                }
                if (!ride.getReceipt().getPreviousFeeItems().isEmpty()) {
                    ride.getRequest().getCustomer().consumeOutstandingFees();
                }
                earningsService.recordPaidRide(ride, payable.method());
                return PaymentStatus.SUCCESS;
            }

            ride.markPaymentPending(at, payable.resultMessage());
            return PaymentStatus.FAILED;
        } catch (RideHailingException e) {
            ride.markPaymentPending(at, "Payment failed: " + e.getMessage());
            throw e;
        }
    }
}
