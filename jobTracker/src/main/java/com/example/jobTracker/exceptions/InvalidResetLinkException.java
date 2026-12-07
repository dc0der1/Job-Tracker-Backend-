package com.example.jobTracker.exceptions;

/** The password reset link is unknown, already used or expired. */
public class InvalidResetLinkException extends RuntimeException {
    public InvalidResetLinkException(String message) {
        super(message);
    }
}
