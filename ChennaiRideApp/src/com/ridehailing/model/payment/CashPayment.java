package com.ridehailing.model.payment;

import com.ridehailing.model.common.Money;
import com.ridehailing.model.user.Captain;

import java.util.Objects;

/**
 * Cash payment collected by the ride captain.
 * Narrows Payable.pay() to throw no checked exceptions.
 */
public class CashPayment implements Payable {

    private final Captain captain;
    private PaymentStatus status = PaymentStatus.NOT_ATTEMPTED;
    private String resultMessage = "Not attempted";

    public CashPayment(Captain captain) {
        this.captain = Objects.requireNonNull(captain, "Captain cannot be null");
    }

    @Override
    public PaymentStatus pay(Money amount) {
        Objects.requireNonNull(amount, "Amount cannot be null");
        if (this.status != PaymentStatus.NOT_ATTEMPTED) {
            throw new IllegalStateException("CashPayment object can only be used once");
        }
        this.status = PaymentStatus.SUCCESS;
        this.resultMessage = "Cash collected " + amount + " by " + captain.getId() + " (" + captain.getName() + ")";
        return this.status;
    }

    @Override
    public PaymentMethod method() {
        return PaymentMethod.CASH;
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
