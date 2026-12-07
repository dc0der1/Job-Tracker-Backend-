package com.example.jobTracker.billing;

/** A finished (or abandoned) Checkout Session, looked up after the customer comes back. */
public record CheckoutSessionInfo(String id, String clientReferenceId, String customerId, String subscriptionId) {
}
