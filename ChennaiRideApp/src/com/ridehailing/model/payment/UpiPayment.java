package com.ridehailing.model.payment;

import com.ridehailing.model.common.Money;

import java.util.Objects;
import java.util.Random;

/**
 * UPI payment that fails during a customer's bank outage window and generates
 * a deterministic 12-digit UPI reference from a seeded Random on success.
 * Narrows Payable.pay() to declare no checked exceptions.
 */
public class UpiPayment implements Payable {

    private final String upiId;
    private final boolean bankOutage;
    private final Random random;
    private PaymentStatus status = PaymentStatus.NOT_ATTEMPTED;
    private String upiReference;
    private String resultMessage = "Not attempted";

    public UpiPayment(String upiId, boolean bankOutage, Random random) {
        if (upiId == null || !upiId.contains("@")) {
            throw new IllegalArgumentException("Invalid UPI ID: " + upiId);
        }
        this.upiId = upiId;
        this.bankOutage = bankOutage;
        this.random = Objects.requireNonNull(random, "Random cannot be null");
    }

    @Override
    public PaymentStatus pay(Money amount) {
        Objects.requireNonNull(amount, "Amount cannot be null");
        if (this.status != PaymentStatus.NOT_ATTEMPTED) {
            throw new IllegalStateException("UpiPayment object can only be used once");
        }
        if (bankOutage) {
            this.status = PaymentStatus.FAILED;
            this.resultMessage = "UPI payment failed due to bank outage for " + upiId;
            return this.status;
        }
        this.upiReference = generateTwelveDigitReference();
        this.status = PaymentStatus.SUCCESS;
        this.resultMessage = "UPI payment of " + amount + " succeeded via " + upiId + " (Ref: " + upiReference + ")";
        return this.status;
    }

    private String generateTwelveDigitReference() {
        StringBuilder sb = new StringBuilder(12);
        sb.append(1 + random.nextInt(9));
        for (int i = 1; i < 12; i++) {
            sb.append(random.nextInt(10));
        }
        return sb.toString();
    }

    public String getUpiReference() {
        return upiReference;
    }

    @Override
    public PaymentMethod method() {
        return PaymentMethod.UPI;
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
