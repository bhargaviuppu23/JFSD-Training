package com.ridehailing.exception;

public class InvalidOtpException extends RideHailingException {

    private final int attemptsLeft;

    public InvalidOtpException(int attemptsLeft, String message) {
        super(message);
        this.attemptsLeft = attemptsLeft;
    }

    public int getAttemptsLeft() {
        return attemptsLeft;
    }
}
