package com.ridehailing.model.payment;

/**
 * Supported payment methods.
 */
public enum PaymentMethod {

    UPI("UPI", true),
    CASH("Cash", false),
    WALLET("Wallet", true);

    private final String displayName;
    private final boolean digital;

    PaymentMethod(String displayName, boolean digital) {
        this.displayName = displayName;
        this.digital = digital;
    }

    public String getDisplayName() {
        return displayName;
    }

    public boolean isDigital() {
        return digital;
    }
}
