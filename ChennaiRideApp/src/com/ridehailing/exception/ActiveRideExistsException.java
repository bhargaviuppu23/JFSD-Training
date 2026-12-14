package com.ridehailing.exception;

public class ActiveRideExistsException extends RideHailingException {

    public ActiveRideExistsException(String message) {
        super(message);
    }
}
