package com.ridehailing.model.user;

/**
 * Operational lifecycle states of a Captain.
 */
public enum CaptainStatus {

    KYC_PENDING("KYC Pending"),
    OFFLINE("Offline"),
    AVAILABLE("Available"),
    ON_RIDE("On Ride");

    private final String label;

    CaptainStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public boolean canReceiveOffers() {
        return this == AVAILABLE;
    }
}
