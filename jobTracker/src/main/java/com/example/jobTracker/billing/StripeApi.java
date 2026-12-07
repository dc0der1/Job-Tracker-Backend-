package com.example.jobTracker.billing;

/** The Stripe calls Trackr makes. An interface, so tests can replace it. */
public interface StripeApi {

    /** True when a secret key is configured. */
    boolean isEnabled();

    /**
     * Creates a customer for the user and returns its id ("cus_…").
     *
     * @param replacing the saved customer Stripe no longer knows, or null for the user's first
     */
    String createCustomer(String email, String name, String userId, String replacing);

    /** Starts a subscription checkout for one price and returns the page's URL. */
    String createCheckoutSession(String customerId, String userId, String priceId, String taxRateId,
                                 String successUrl, String cancelUrl);

    /** Opens the customer portal (cancel, change card, switch plan, receipts) and returns its URL. */
    String createPortalSession(String customerId, String returnUrl);

    CheckoutSessionInfo getCheckoutSession(String sessionId);

    StripeSubscription getSubscription(String subscriptionId);

    /**
     * Deletes the customer, for a deleted Trackr account. Stripe cancels its
     * subscriptions right away; invoices and payments stay in Stripe's records.
     */
    void deleteCustomer(String customerId);
}
