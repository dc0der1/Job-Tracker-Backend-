package com.example.jobTracker.integrationTest;

import com.example.jobTracker.billing.CheckoutSessionInfo;
import com.example.jobTracker.billing.StripeApi;
import com.example.jobTracker.billing.StripeException;
import com.example.jobTracker.billing.StripeSubscription;
import com.example.jobTracker.billing.WebhookSignature;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.repositories.IColumnRepository;
import com.example.jobTracker.repositories.IDocumentRepository;
import com.example.jobTracker.repositories.IFolderRepository;
import com.example.jobTracker.repositories.IJobRepository;
import com.example.jobTracker.repositories.IKanbanRepository;
import com.example.jobTracker.repositories.IUserRepository;
import com.example.jobTracker.services.BillingService;
import com.example.jobTracker.services.JwtService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Buying Premium through Stripe: checkout, coming back, webhooks and the portal. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "stripe.price-monthly=price_month",
        "stripe.price-yearly=price_year",
        "stripe.tax-rate=txr_moms",
        "stripe.webhook-secret=whsec_test",
        "app.url=https://trackr.test",
})
class BillingTest {

    private static final String SECRET = "whsec_test";

    @Autowired private MockMvc mockMvc;
    @Autowired private IUserRepository userRepository;
    @Autowired private IKanbanRepository kanbanRepository;
    @Autowired private IColumnRepository columnRepository;
    @Autowired private IJobRepository jobRepository;
    @Autowired private IFolderRepository folderRepository;
    @Autowired private IDocumentRepository documentRepository;
    @Autowired private JwtService jwtService;

    @MockitoBean private StripeApi stripe;

    private UserEntity user;
    private String token;
    private final Instant periodEnd = Instant.now().plus(Duration.ofDays(30)).truncatedTo(ChronoUnit.SECONDS);

    @BeforeEach
    void setUp() {
        cleanUp();
        user = userRepository.save(new UserEntity("Buyer", "buyer@example.com", "Password123@", new ArrayList<>()));
        token = jwtService.generateToken(user);
        when(stripe.isEnabled()).thenReturn(true);
        when(stripe.createCustomer(anyString(), anyString(), anyString(), isNull())).thenReturn("cus_1");
        when(stripe.createCheckoutSession(anyString(), anyString(), anyString(), any(), anyString(), anyString()))
                .thenReturn("https://checkout.stripe.test/c/pay/cs_1");
        when(stripe.createPortalSession(anyString(), anyString())).thenReturn("https://billing.stripe.test/p/session");
    }

    @AfterEach
    void cleanUp() {
        documentRepository.deleteAll();
        folderRepository.deleteAll();
        jobRepository.deleteAll();
        columnRepository.deleteAll();
        kanbanRepository.deleteAll();
        userRepository.deleteAll();
    }

    private ResultActions perform(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.header("Authorization", "Bearer " + token));
    }

    private ResultActions checkout(String interval) throws Exception {
        return perform(post("/api/billing/checkout").contentType(MediaType.APPLICATION_JSON)
                .content("{\"interval\":\"" + interval + "\"}"));
    }

    private StripeSubscription subscription(String id, String status, boolean cancelling, String interval) {
        return new StripeSubscription(id, "cus_1", status, cancelling, periodEnd, interval);
    }

    private ResultActions webhook(String payload, String signature) throws Exception {
        MockHttpServletRequestBuilder request = post("/api/billing/webhook").contentType(MediaType.APPLICATION_JSON).content(payload);
        if (signature != null) request.header("Stripe-Signature", signature);
        return mockMvc.perform(request);
    }

    private static String sign(String payload) {
        long t = Instant.now().getEpochSecond();
        return "t=" + t + ",v1=" + WebhookSignature.sign(t + "." + payload, SECRET);
    }

    private static String subscriptionEvent(String type, String subscriptionId) {
        return "{\"id\":\"evt_1\",\"type\":\"" + type + "\",\"data\":{\"object\":{\"id\":\"" + subscriptionId
                + "\",\"object\":\"subscription\",\"customer\":\"cus_1\"}}}";
    }

    @Test
    void checkout_isRefused_untilStripeIsSetUp() throws Exception {
        when(stripe.isEnabled()).thenReturn(false);
        checkout("MONTH").andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.billing").value(BillingService.NOT_SET_UP));
        perform(get("/api/account")).andExpect(jsonPath("$.paymentsEnabled").value(false));
    }

    @Test
    void checkout_createsOneCustomer_andUsesThePriceAndVatRate() throws Exception {
        checkout("MONTH").andExpect(status().isOk())
                .andExpect(jsonPath("$.url").value("https://checkout.stripe.test/c/pay/cs_1"));
        checkout("YEAR").andExpect(status().isOk());

        verify(stripe, times(1)).createCustomer("buyer@example.com", "Buyer", user.getId().toString(), null);
        verify(stripe).createCheckoutSession(eq("cus_1"), eq(user.getId().toString()), eq("price_month"), eq("txr_moms"),
                eq("https://trackr.test/dashboard/plan/return?session_id={CHECKOUT_SESSION_ID}"),
                eq("https://trackr.test/dashboard/plan?checkout=cancelled"));
        verify(stripe).createCheckoutSession(eq("cus_1"), anyString(), eq("price_year"), any(), anyString(), anyString());
        assertThat(userRepository.findById(user.getId()).orElseThrow().getStripeCustomerId()).isEqualTo("cus_1");

        checkout("WEEKLY").andExpect(status().isBadRequest());
        perform(get("/api/account")).andExpect(jsonPath("$.paymentsEnabled").value(true));
    }

    @Test
    void checkout_replacesACustomerStripeNoLongerKnows() throws Exception {
        // Saved while Stripe was in test mode; the live key can't see it.
        user.setStripeCustomerId("cus_test");
        userRepository.save(user);
        StripeException missing = new StripeException("No such customer", null, "resource_missing", "customer");
        when(stripe.createCheckoutSession(eq("cus_test"), anyString(), anyString(), any(), anyString(), anyString())).thenThrow(missing);
        when(stripe.createCustomer(anyString(), anyString(), anyString(), eq("cus_test"))).thenReturn("cus_live");

        checkout("MONTH").andExpect(status().isOk())
                .andExpect(jsonPath("$.url").value("https://checkout.stripe.test/c/pay/cs_1"));

        verify(stripe).createCustomer("buyer@example.com", "Buyer", user.getId().toString(), "cus_test");
        verify(stripe).createCheckoutSession(eq("cus_live"), anyString(), eq("price_month"), any(), anyString(), anyString());
        assertThat(userRepository.findById(user.getId()).orElseThrow().getStripeCustomerId()).isEqualTo("cus_live");
    }

    @Test
    void checkout_otherStripeErrors_areNotRetried() throws Exception {
        when(stripe.createCheckoutSession(anyString(), anyString(), anyString(), any(), anyString(), anyString()))
                .thenThrow(new StripeException("No such price", null, "resource_missing", "line_items[0][price]"));

        checkout("MONTH").andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.billing").value(BillingService.UNAVAILABLE));
        verify(stripe, times(1)).createCustomer(anyString(), anyString(), anyString(), isNull());
        verify(stripe, times(1)).createCheckoutSession(anyString(), anyString(), anyString(), any(), anyString(), anyString());
    }

    @Test
    void comingBackFromCheckout_turnsPremiumOn_rightAway() throws Exception {
        checkout("MONTH");
        when(stripe.getCheckoutSession("cs_1")).thenReturn(new CheckoutSessionInfo("cs_1", user.getId().toString(), "cus_1", "sub_1"));
        when(stripe.getSubscription("sub_1")).thenReturn(subscription("sub_1", "active", false, "month"));

        perform(post("/api/billing/checkout/sync").contentType(MediaType.APPLICATION_JSON).content("{\"sessionId\":\"cs_1\"}"))
                .andExpect(status().isNoContent());

        perform(get("/api/account"))
                .andExpect(jsonPath("$.plan").value("PREMIUM"))
                .andExpect(jsonPath("$.premiumUntil").value(periodEnd.plus(BillingService.GRACE).toString()))
                .andExpect(jsonPath("$.billingInterval").value("MONTH"))
                .andExpect(jsonPath("$.billingPeriodEnd").value(periodEnd.toString()))
                .andExpect(jsonPath("$.subscriptionCancelling").value(false))
                .andExpect(jsonPath("$.canManageBilling").value(true));

        // Already Premium: no second subscription.
        checkout("YEAR").andExpect(status().isConflict()).andExpect(jsonPath("$.billing").value(BillingService.ALREADY_PREMIUM));
    }

    @Test
    void someoneElsesCheckout_isNotFound() throws Exception {
        when(stripe.getCheckoutSession("cs_other")).thenReturn(new CheckoutSessionInfo("cs_other", "someone-else", "cus_9", "sub_9"));
        perform(post("/api/billing/checkout/sync").contentType(MediaType.APPLICATION_JSON).content("{\"sessionId\":\"cs_other\"}"))
                .andExpect(status().isNotFound());
        verify(stripe, never()).getSubscription(anyString());
        perform(get("/api/account")).andExpect(jsonPath("$.plan").value("FREE"));
    }

    @Test
    void webhook_needsAValidSignature() throws Exception {
        String payload = subscriptionEvent("customer.subscription.updated", "sub_1");
        webhook(payload, null).andExpect(status().isBadRequest());
        webhook(payload, "t=" + Instant.now().getEpochSecond() + ",v1=deadbeef").andExpect(status().isBadRequest());
        // A correct signature from more than five minutes ago is a replay.
        long old = Instant.now().minus(Duration.ofMinutes(10)).getEpochSecond();
        webhook(payload, "t=" + old + ",v1=" + WebhookSignature.sign(old + "." + payload, SECRET)).andExpect(status().isBadRequest());
        verify(stripe, never()).getSubscription(anyString());
    }

    @Test
    void webhooks_followTheSubscription_fromPaymentToCancellation() throws Exception {
        String completed = "{\"type\":\"checkout.session.completed\",\"data\":{\"object\":{\"id\":\"cs_1\",\"object\":\"checkout.session\","
                + "\"client_reference_id\":\"" + user.getId() + "\",\"customer\":\"cus_1\",\"subscription\":\"sub_1\"}}}";
        when(stripe.getSubscription("sub_1")).thenReturn(subscription("sub_1", "active", false, "year"));
        webhook(completed, sign(completed)).andExpect(status().isOk());
        perform(get("/api/account")).andExpect(jsonPath("$.plan").value("PREMIUM")).andExpect(jsonPath("$.billingInterval").value("YEAR"));

        // Cancelled in the portal: still Premium until the period ends.
        when(stripe.getSubscription("sub_1")).thenReturn(subscription("sub_1", "active", true, "year"));
        String updated = subscriptionEvent("customer.subscription.updated", "sub_1");
        webhook(updated, sign(updated)).andExpect(status().isOk());
        perform(get("/api/account")).andExpect(jsonPath("$.plan").value("PREMIUM")).andExpect(jsonPath("$.subscriptionCancelling").value(true));

        // The period is over and Stripe ends the subscription.
        when(stripe.getSubscription("sub_1")).thenReturn(subscription("sub_1", "canceled", false, "year"));
        String deleted = subscriptionEvent("customer.subscription.deleted", "sub_1");
        webhook(deleted, sign(deleted)).andExpect(status().isOk());
        perform(get("/api/account"))
                .andExpect(jsonPath("$.plan").value("FREE"))
                .andExpect(jsonPath("$.billingInterval").doesNotExist())
                .andExpect(jsonPath("$.canManageBilling").value(true));

        // Events Trackr doesn't act on are accepted and ignored.
        String other = "{\"type\":\"invoice.created\",\"data\":{\"object\":{\"id\":\"in_1\"}}}";
        webhook(other, sign(other)).andExpect(status().isOk());
    }

    @Test
    void anOldSubscriptionEnding_doesNotEndANewerOne() throws Exception {
        UserEntity fresh = userRepository.findById(user.getId()).orElseThrow();
        fresh.setStripeCustomerId("cus_1");
        userRepository.save(fresh);

        when(stripe.getSubscription("sub_new")).thenReturn(subscription("sub_new", "active", false, "month"));
        String created = subscriptionEvent("customer.subscription.created", "sub_new");
        webhook(created, sign(created)).andExpect(status().isOk());

        when(stripe.getSubscription("sub_old")).thenReturn(subscription("sub_old", "canceled", false, "month"));
        String deleted = subscriptionEvent("customer.subscription.deleted", "sub_old");
        webhook(deleted, sign(deleted)).andExpect(status().isOk());

        perform(get("/api/account")).andExpect(jsonPath("$.plan").value("PREMIUM"));
    }

    @Test
    void portal_needsACustomer() throws Exception {
        perform(post("/api/billing/portal")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.billing").value(BillingService.NO_SUBSCRIPTION));
        checkout("MONTH");
        perform(post("/api/billing/portal")).andExpect(status().isOk())
                .andExpect(jsonPath("$.url").value("https://billing.stripe.test/p/session"));
        verify(stripe).createPortalSession("cus_1", "https://trackr.test/dashboard/plan");
    }
}
