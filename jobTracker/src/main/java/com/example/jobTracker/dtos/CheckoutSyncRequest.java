package com.example.jobTracker.dtos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body for POST /api/billing/checkout/sync: the Checkout Session the customer came back from. */
public record CheckoutSyncRequest(@NotBlank @Size(max = 255) String sessionId) {
}
