package com.example.jobTracker.exceptions;

/** The "confirm your email" link is unknown or already used. */
public class InvalidConfirmLinkException extends RuntimeException {
    public InvalidConfirmLinkException(String message) {
        super(message);
    }
}
