package com.example.jobTracker.billing;

/** Stripe refused a call or couldn't be reached. */
public class StripeException extends RuntimeException {
    public StripeException(String message, Throwable cause) {
        super(message, cause);
    }

    public StripeException(String message) {
        super(message);
    }
}
