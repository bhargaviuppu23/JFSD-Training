package com.ridehailing.model.payment;

/**
 * Execution state of a single-use Payable instance.
 */
public enum PaymentStatus {
    NOT_ATTEMPTED,
    SUCCESS,
    FAILED
}
