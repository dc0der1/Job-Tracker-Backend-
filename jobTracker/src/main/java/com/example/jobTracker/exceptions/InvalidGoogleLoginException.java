package com.example.jobTracker.exceptions;

/** The Google ID token was invalid, or can't be used to sign in. Reported as {"Invalid login": message}. */
public class InvalidGoogleLoginException extends RuntimeException {
    public InvalidGoogleLoginException(String message) {
        super(message);
    }
}
