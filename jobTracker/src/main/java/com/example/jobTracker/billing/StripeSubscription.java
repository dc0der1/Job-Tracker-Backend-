package com.example.jobTracker.billing;

import java.time.Instant;

/**
 * The parts of a Stripe subscription Trackr needs.
 *
 * @param status     Stripe's status: active, trialing, past_due, canceled, unpaid, incomplete…
 * @param cancelling set to end at the end of the paid period (cancelled, but still paid for)
 * @param paidUntil  the end of the current billing period
 * @param interval   "month" or "year"
 */
public record StripeSubscription(
        String id,
        String customerId,
        String status,
        boolean cancelling,
        Instant paidUntil,
        String interval
) {
    /** Statuses in which the customer has paid (or Stripe is still retrying a renewal). */
    public boolean grantsPremium() {
        return "active".equals(status) || "trialing".equals(status) || "past_due".equals(status);
    }
}
