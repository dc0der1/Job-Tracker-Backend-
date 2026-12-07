package com.example.jobTracker.billing;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/** Reading subscriptions from both the current and the pre-2025 Stripe API. */
class StripeRestApiTest {

    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void readsThePeriodFromTheItem_inCurrentApiVersions() {
        StripeSubscription s = StripeRestApi.parseSubscription(json.readTree("""
                {"id":"sub_1","customer":"cus_1","status":"active","cancel_at_period_end":false,"cancel_at":null,
                 "items":{"data":[{"current_period_end":1798761600,"price":{"recurring":{"interval":"year"}}}]}}"""));
        assertThat(s.id()).isEqualTo("sub_1");
        assertThat(s.customerId()).isEqualTo("cus_1");
        assertThat(s.paidUntil()).isEqualTo(Instant.ofEpochSecond(1798761600));
        assertThat(s.interval()).isEqualTo("year");
        assertThat(s.cancelling()).isFalse();
        assertThat(s.grantsPremium()).isTrue();
    }

    @Test
    void readsThePeriodFromTheSubscription_inOlderApiVersions_andSeesCancellation() {
        StripeSubscription s = StripeRestApi.parseSubscription(json.readTree("""
                {"id":"sub_2","customer":"cus_2","status":"past_due","current_period_end":1798761600,"cancel_at":1798761600,
                 "items":{"data":[{"price":{"recurring":{"interval":"month"}}}]}}"""));
        assertThat(s.paidUntil()).isEqualTo(Instant.ofEpochSecond(1798761600));
        assertThat(s.cancelling()).isTrue();
        assertThat(s.grantsPremium()).isTrue();
        assertThat(StripeRestApi.parseSubscription(json.readTree("{\"status\":\"canceled\"}")).grantsPremium()).isFalse();
    }
}
