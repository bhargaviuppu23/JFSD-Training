package com.ridehailing.model.payment;

import com.ridehailing.exception.InsufficientWalletBalanceException;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.user.Customer;

import java.util.Objects;

/**
 * Wallet payment that debits the customer's in-app wallet.
 * Narrows Payable.pay() to throw only InsufficientWalletBalanceException.
 */
public class WalletPayment implements Payable {

    private final Customer customer;
    private PaymentStatus status = PaymentStatus.NOT_ATTEMPTED;
    private String resultMessage = "Not attempted";

    public WalletPayment(Customer customer) {
        this.customer = Objects.requireNonNull(customer, "Customer cannot be null");
    }

    @Override
    public PaymentStatus pay(Money amount) throws InsufficientWalletBalanceException {
        Objects.requireNonNull(amount, "Amount cannot be null");
        if (this.status != PaymentStatus.NOT_ATTEMPTED) {
            throw new IllegalStateException("WalletPayment object can only be used once");
        }
        try {
            customer.debitWallet(amount);
            this.status = PaymentStatus.SUCCESS;
            this.resultMessage = "Wallet debited " + amount + " (remaining: " + customer.getWalletBalance() + ")";
            return this.status;
        } catch (InsufficientWalletBalanceException e) {
            this.status = PaymentStatus.FAILED;
            this.resultMessage = e.getMessage();
            throw e;
        }
    }

    @Override
    public PaymentMethod method() {
        return PaymentMethod.WALLET;
    }

    @Override
    public PaymentStatus status() {
        return status;
    }

    @Override
    public String resultMessage() {
        return resultMessage;
    }
}
