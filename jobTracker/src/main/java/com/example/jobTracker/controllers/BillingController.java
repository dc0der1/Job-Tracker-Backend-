package com.example.jobTracker.controllers;

import com.example.jobTracker.dtos.CheckoutRequest;
import com.example.jobTracker.dtos.CheckoutSyncRequest;
import com.example.jobTracker.dtos.RedirectResponse;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.services.BillingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/billing")
@RequiredArgsConstructor
public class BillingController {

    /** Called by Stripe, not the frontend: checked by its signature instead of a login. */
    public static final String WEBHOOK_PATH = "/api/billing/webhook";

    private final BillingService billingService;

    /** Starts paying for Premium; answers with Stripe's checkout page. */
    @PostMapping("/checkout")
    public ResponseEntity<?> checkout(@RequestBody @Valid CheckoutRequest request, @AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.ok(new RedirectResponse(billingService.checkout(user, request.interval())));
    }

    /** Confirms a checkout the user just came back from. */
    @PostMapping("/checkout/sync")
    public ResponseEntity<?> syncCheckout(@RequestBody @Valid CheckoutSyncRequest request, @AuthenticationPrincipal UserEntity user) {
        billingService.syncCheckout(user, request.sessionId());
        return ResponseEntity.noContent().build();
    }

    /** Stripe's page for managing the subscription. */
    @PostMapping("/portal")
    public ResponseEntity<?> portal(@AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.ok(new RedirectResponse(billingService.portal(user)));
    }

    /** Subscription changes from Stripe. The raw body is needed to check the signature. */
    @PostMapping("/webhook")
    public ResponseEntity<?> webhook(@RequestBody String payload, @RequestHeader(value = "Stripe-Signature", required = false) String signature) {
        billingService.handleWebhook(payload, signature);
        return ResponseEntity.ok().build();
    }
}
