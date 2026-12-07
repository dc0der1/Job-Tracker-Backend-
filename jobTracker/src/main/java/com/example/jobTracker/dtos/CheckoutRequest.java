package com.example.jobTracker.dtos;

import com.example.jobTracker.billing.BillingInterval;
import jakarta.validation.constraints.NotNull;

/** Body for POST /api/billing/checkout. */
public record CheckoutRequest(@NotNull(message = "Please choose monthly or yearly.") BillingInterval interval) {
}
