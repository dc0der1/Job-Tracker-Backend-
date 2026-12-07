package com.example.jobTracker.billing;

/** How often Premium is paid for. */
public enum BillingInterval {
    MONTH,
    YEAR;

    /** From Stripe's "month" / "year"; null for anything else. */
    public static BillingInterval fromStripe(String interval) {
        if ("month".equals(interval)) return MONTH;
        if ("year".equals(interval)) return YEAR;
        return null;
    }
}
