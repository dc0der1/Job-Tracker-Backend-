package com.example.jobTracker.billing;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;

/**
 * Talks to Stripe's REST API directly (form-encoded requests, JSON answers).
 * Stripe's Java library leans on reflection, which a native image would need
 * hints for; the handful of calls here don't need it.
 */
@Slf4j
@Component
public class StripeRestApi implements StripeApi {

    private final String secretKey;
    private final RestClient client;
    private final JsonMapper json;

    public StripeRestApi(
            @Value("${stripe.secret-key:}") String secretKey,
            @Value("${stripe.api-url:https://api.stripe.com}") String baseUrl,
            JsonMapper json
    ) {
        this.secretKey = secretKey;
        this.json = json;
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        factory.setReadTimeout(Duration.ofSeconds(20));
        this.client = RestClient.builder().requestFactory(factory).baseUrl(baseUrl).build();
        if (!isEnabled()) log.warn("Stripe isn't configured (STRIPE_SECRET_KEY): Premium can't be bought.");
    }

    @Override
    public boolean isEnabled() {
        return secretKey != null && !secretKey.isBlank();
    }

    @Override
    public String createCustomer(String email, String name, String userId, String replacing) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("email", email);
        if (name != null) form.add("name", name);
        form.add("metadata[userId]", userId);
        // The same user never gets two customers, even if they double-click. A
        // replacement needs its own key, or Stripe would hand back the old answer.
        String key = "customer-" + userId + (replacing == null ? "" : "-replaces-" + replacing);
        return post("/v1/customers", form, key).path("id").asString();
    }

    @Override
    public String createCheckoutSession(String customerId, String userId, String priceId, String taxRateId,
                                        String successUrl, String cancelUrl) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("mode", "subscription");
        form.add("customer", customerId);
        form.add("client_reference_id", userId);
        form.add("line_items[0][price]", priceId);
        form.add("line_items[0][quantity]", "1");
        if (taxRateId != null && !taxRateId.isBlank()) form.add("line_items[0][tax_rates][0]", taxRateId);
        form.add("subscription_data[metadata][userId]", userId);
        form.add("allow_promotion_codes", "true");
        form.add("success_url", successUrl);
        form.add("cancel_url", cancelUrl);
        return post("/v1/checkout/sessions", form, null).path("url").asString();
    }

    @Override
    public String createPortalSession(String customerId, String returnUrl) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("customer", customerId);
        form.add("return_url", returnUrl);
        return post("/v1/billing_portal/sessions", form, null).path("url").asString();
    }

    @Override
    public CheckoutSessionInfo getCheckoutSession(String sessionId) {
        JsonNode s = get("/v1/checkout/sessions/" + sessionId);
        return new CheckoutSessionInfo(
                text(s, "id"), text(s, "client_reference_id"), text(s, "customer"), text(s, "subscription"));
    }

    @Override
    public StripeSubscription getSubscription(String subscriptionId) {
        return parseSubscription(get("/v1/subscriptions/" + subscriptionId));
    }

    @Override
    public void deleteCustomer(String customerId) {
        String path = "/v1/customers/" + customerId;
        try {
            client.delete().uri(path)
                    .headers(h -> h.setBearerAuth(secretKey))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException e) {
            throw failed(path, e);
        }
    }

    /**
     * Reads a subscription object. Since Stripe's 2025-03-31 API version the
     * billing period is on the subscription's item, not the subscription; both
     * places are read so either API version works.
     */
    static StripeSubscription parseSubscription(JsonNode s) {
        JsonNode item = s.path("items").path("data").path(0);
        long periodEnd = item.path("current_period_end").asLong(0);
        if (periodEnd == 0) periodEnd = s.path("current_period_end").asLong(0);
        String interval = item.path("price").path("recurring").path("interval").asString("");
        boolean cancelling = s.path("cancel_at_period_end").asBoolean(false)
                || (!s.path("cancel_at").isMissingNode() && !s.path("cancel_at").isNull());
        return new StripeSubscription(
                text(s, "id"),
                text(s, "customer"),
                text(s, "status"),
                cancelling,
                periodEnd == 0 ? null : Instant.ofEpochSecond(periodEnd),
                interval.isEmpty() ? null : interval
        );
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isString() ? value.asString() : null;
    }

    private JsonNode post(String path, MultiValueMap<String, String> form, String idempotencyKey) {
        try {
            String body = client.post().uri(path)
                    .headers(h -> {
                        h.setBearerAuth(secretKey);
                        if (idempotencyKey != null) h.set("Idempotency-Key", idempotencyKey);
                    })
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(String.class);
            return json.readTree(body);
        } catch (RestClientException e) {
            throw failed(path, e);
        }
    }

    private JsonNode get(String path) {
        try {
            String body = client.get().uri(path)
                    .headers(h -> h.setBearerAuth(secretKey))
                    .retrieve()
                    .body(String.class);
            return json.readTree(body);
        } catch (RestClientException e) {
            throw failed(path, e);
        }
    }

    /** Keeps Stripe's error code and parameter, so callers can tell "no such customer" apart. */
    private StripeException failed(String path, RestClientException e) {
        String code = null;
        String param = null;
        if (e instanceof RestClientResponseException response) {
            try {
                JsonNode error = json.readTree(response.getResponseBodyAsString()).path("error");
                code = text(error, "code");
                param = text(error, "param");
            } catch (RuntimeException ignored) {
                // Not Stripe's JSON (a proxy's error page, say): keep just the message.
            }
        }
        return new StripeException("Stripe call " + path + " failed: " + e.getMessage(), e, code, param);
    }
}
