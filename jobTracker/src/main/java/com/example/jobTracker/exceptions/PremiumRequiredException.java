package com.example.jobTracker.exceptions;

/**
 * A Premium-only feature was used on the free plan. Reported as 402
 * {premium: message}; not 403, which the frontend treats as a signed-out session.
 */
public class PremiumRequiredException extends RuntimeException {
    public PremiumRequiredException(String message) {
        super(message);
    }
}
