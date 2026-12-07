package com.example.jobTracker.services;

import com.example.jobTracker.billing.BillingException;
import com.example.jobTracker.billing.BillingInterval;
import com.example.jobTracker.billing.CheckoutSessionInfo;
import com.example.jobTracker.billing.StripeApi;
import com.example.jobTracker.billing.StripeException;
import com.example.jobTracker.billing.StripeSubscription;
import com.example.jobTracker.billing.WebhookSignature;
import com.example.jobTracker.entities.Plan;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.repositories.IUserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Buying and managing Premium through Stripe. Stripe is the source of truth:
 * whenever it reports a change (webhook) or the user returns from checkout,
 * the subscription is fetched again and premiumUntil set from it.
 */
@Slf4j
@Service
public class BillingService {

    public static final String NOT_SET_UP = "Payments aren’t set up yet. Please try again later.";
    public static final String ALREADY_PREMIUM = "You already have Premium.";
    public static final String NO_SUBSCRIPTION = "There’s no subscription to manage on this account.";
    public static final String UNAVAILABLE = "We couldn’t reach the payment provider. Please try again in a moment.";
    public static final String UNKNOWN_CHECKOUT = "We couldn’t find that payment.";

    /**
     * Premium runs a day past the paid period, so a renewal that Stripe charges
     * a little after midnight never leaves a gap.
     */
    public static final Duration GRACE = Duration.ofDays(1);

    private final StripeApi stripe;
    private final IUserRepository userRepository;
    private final JsonMapper json;
    private final String monthlyPrice;
    private final String yearlyPrice;
    private final String taxRate;
    private final String webhookSecret;
    private final String appUrl;

    public BillingService(
            StripeApi stripe,
            IUserRepository userRepository,
            JsonMapper json,
            @Value("${stripe.price-monthly:}") String monthlyPrice,
            @Value("${stripe.price-yearly:}") String yearlyPrice,
            @Value("${stripe.tax-rate:}") String taxRate,
            @Value("${stripe.webhook-secret:}") String webhookSecret,
            @Value("${app.url:http://localhost:3000}") String appUrl
    ) {
        this.stripe = stripe;
        this.userRepository = userRepository;
        this.json = json;
        this.monthlyPrice = monthlyPrice;
        this.yearlyPrice = yearlyPrice;
        this.taxRate = taxRate;
        this.webhookSecret = webhookSecret;
        this.appUrl = appUrl.replaceAll("/+$", "");
    }

    /** Premium can be bought: Stripe and both prices are configured. */
    public boolean paymentsEnabled() {
        return stripe.isEnabled() && !monthlyPrice.isBlank() && !yearlyPrice.isBlank();
    }

    /** Starts a checkout for Premium and returns Stripe's payment page. */
    @Transactional
    public String checkout(UserEntity principal, BillingInterval interval) {
        if (!paymentsEnabled()) throw new BillingException(503, NOT_SET_UP);
        UserEntity user = fresh(principal);
        if (user.currentPlan() == Plan.PREMIUM) throw new BillingException(409, ALREADY_PREMIUM);
        try {
            if (user.getStripeCustomerId() == null) newCustomer(user, null);
            try {
                return checkoutSession(user, interval);
            } catch (StripeException e) {
                if (!e.isMissing("customer")) throw e;
                // Saved under another key (test mode before going live, say): start over with a new customer.
                log.warn("Stripe doesn't know customer {} of user {}; creating a new one", user.getStripeCustomerId(), user.getId());
                newCustomer(user, user.getStripeCustomerId());
                return checkoutSession(user, interval);
            }
        } catch (StripeException e) {
            log.error("Couldn't start checkout for user {}", user.getId(), e);
            throw new BillingException(502, UNAVAILABLE);
        }
    }

    private void newCustomer(UserEntity user, String replacing) {
        user.setStripeCustomerId(stripe.createCustomer(user.getEmail(), user.getUsername(), user.getId().toString(), replacing));
        userRepository.save(user);
    }

    private String checkoutSession(UserEntity user, BillingInterval interval) {
        return stripe.createCheckoutSession(
                user.getStripeCustomerId(),
                user.getId().toString(),
                interval == BillingInterval.YEAR ? yearlyPrice : monthlyPrice,
                taxRate,
                // Stripe fills in {CHECKOUT_SESSION_ID}; the return route confirms the payment, then opens the plan page.
                appUrl + "/dashboard/plan/return?session_id={CHECKOUT_SESSION_ID}",
                appUrl + "/dashboard/plan?checkout=cancelled");
    }

    /** Stripe's page for cancelling, changing card or plan, and receipts. */
    @Transactional(readOnly = true)
    public String portal(UserEntity principal) {
        if (!stripe.isEnabled()) throw new BillingException(503, NOT_SET_UP);
        UserEntity user = fresh(principal);
        if (user.getStripeCustomerId() == null) throw new BillingException(404, NO_SUBSCRIPTION);
        try {
            return stripe.createPortalSession(user.getStripeCustomerId(), appUrl + "/dashboard/plan");
        } catch (StripeException e) {
            // A customer from test mode: there's nothing to manage under the live key.
            if (e.isMissing("customer")) throw new BillingException(404, NO_SUBSCRIPTION);
            log.error("Couldn't open the billing portal for user {}", user.getId(), e);
            throw new BillingException(502, UNAVAILABLE);
        }
    }

    /**
     * Called when the user comes back from checkout, so Premium is on straight
     * away instead of when the webhook arrives. Only the user's own checkout counts.
     */
    @Transactional
    public void syncCheckout(UserEntity principal, String sessionId) {
        if (!stripe.isEnabled()) throw new BillingException(503, NOT_SET_UP);
        UserEntity user = fresh(principal);
        try {
            CheckoutSessionInfo session = stripe.getCheckoutSession(sessionId);
            if (!user.getId().toString().equals(session.clientReferenceId())) {
                throw new BillingException(404, UNKNOWN_CHECKOUT);
            }
            if (session.subscriptionId() != null) apply(user, stripe.getSubscription(session.subscriptionId()));
        } catch (StripeException e) {
            log.warn("Couldn't confirm checkout {} for user {}: {}", sessionId, user.getId(), e.getMessage());
            throw new BillingException(404, UNKNOWN_CHECKOUT);
        }
    }

    /**
     * Handles a webhook from Stripe. Answers with an exception (so Stripe tries
     * again later) only when the signature is wrong or Stripe can't be reached.
     */
    @Transactional
    public void handleWebhook(String payload, String signature) {
        if (!WebhookSignature.isValid(payload, signature, webhookSecret, Instant.now())) {
            throw new BillingException(400, "Invalid signature");
        }
        JsonNode event;
        try {
            event = json.readTree(payload);
        } catch (JacksonException e) {
            throw new BillingException(400, "Invalid payload");
        }
        String type = event.path("type").asString("");
        JsonNode object = event.path("data").path("object");

        String subscriptionId;
        String userId = null;
        if (type.equals("checkout.session.completed")) {
            subscriptionId = textOrNull(object.path("subscription"));
            userId = textOrNull(object.path("client_reference_id"));
        } else if (type.startsWith("customer.subscription.")) {
            subscriptionId = textOrNull(object.path("id"));
            userId = textOrNull(object.path("metadata").path("userId"));
        } else {
            return; // Not an event Trackr acts on.
        }
        if (subscriptionId == null) return;

        // Fetch the subscription again: events can arrive late or out of order,
        // and Stripe's current state is what counts.
        StripeSubscription subscription = stripe.getSubscription(subscriptionId);
        Optional<UserEntity> user = userRepository.findByStripeCustomerId(subscription.customerId());
        if (user.isEmpty() && userId != null) {
            try {
                user = userRepository.findById(UUID.fromString(userId));
            } catch (IllegalArgumentException ignored) {
                // Not one of ours.
            }
        }
        if (user.isEmpty()) {
            log.warn("Stripe subscription {} ({}) matches no account", subscription.id(), type);
            return;
        }
        apply(user.get(), subscription);
    }

    /** Sets Premium from the subscription's state. */
    void apply(UserEntity user, StripeSubscription subscription) {
        boolean current = user.getStripeSubscriptionId() == null || user.getStripeSubscriptionId().equals(subscription.id());
        // An old subscription ending mustn't switch off a newer one.
        if (!current && !subscription.grantsPremium()) return;

        if (user.getStripeCustomerId() == null) user.setStripeCustomerId(subscription.customerId());
        user.setStripeSubscriptionId(subscription.id());
        user.setSubscriptionStatus(subscription.status());
        user.setBillingInterval(BillingInterval.fromStripe(subscription.interval()));
        user.setSubscriptionCancelling(subscription.cancelling());

        Instant now = Instant.now();
        if (subscription.grantsPremium() && subscription.paidUntil() != null) {
            user.setPremiumUntil(subscription.paidUntil().plus(GRACE));
        } else if (!subscription.grantsPremium()
                && !"incomplete".equals(subscription.status())
                && user.getPremiumUntil() != null && user.getPremiumUntil().isAfter(now)) {
            // Ended (cancelled for good, or never paid): Premium stops now.
            user.setPremiumUntil(now);
        }
        userRepository.save(user);
    }

    private UserEntity fresh(UserEntity principal) {
        return userRepository.findById(principal.getId()).orElseThrow();
    }

    private static String textOrNull(JsonNode node) {
        return node.isString() && !node.asString().isBlank() ? node.asString() : null;
    }
}
