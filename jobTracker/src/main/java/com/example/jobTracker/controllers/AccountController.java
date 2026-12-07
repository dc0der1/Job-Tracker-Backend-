package com.example.jobTracker.controllers;

import com.example.jobTracker.dtos.DeleteAccountRequest;
import com.example.jobTracker.dtos.FreePlanChoiceRequest;
import com.example.jobTracker.dtos.ReminderSettingsRequest;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.services.AccountDeletionService;
import com.example.jobTracker.services.AccountService;
import com.example.jobTracker.services.EmailConfirmationService;
import com.example.jobTracker.services.PlanLockService;
import com.example.jobTracker.services.ReminderService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/account")
@RequiredArgsConstructor
public class AccountController {

    private final AccountService accountService;
    private final PlanLockService planLockService;
    private final ReminderService reminderService;
    private final EmailConfirmationService emailConfirmationService;
    private final AccountDeletionService accountDeletionService;

    /** The signed-in account's plan, its limits and current usage. */
    @GetMapping
    public ResponseEntity<?> getAccount(@AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.ok(accountService.getAccount(user));
    }

    /** After Premium ends: keep exactly these items usable and lock the rest. Once per downgrade. */
    @PostMapping("/free-plan/choose")
    public ResponseEntity<?> chooseWhatToKeep(
            @RequestBody FreePlanChoiceRequest request,
            @AuthenticationPrincipal UserEntity user
    ) {
        planLockService.choose(user, request);
        return ResponseEntity.ok(accountService.getAccount(user));
    }

    /** Follow-up and deadline reminder emails on or off. */
    @PatchMapping("/reminders")
    public ResponseEntity<?> setReminders(
            @Valid @RequestBody ReminderSettingsRequest request,
            @AuthenticationPrincipal UserEntity user
    ) {
        reminderService.setReminderEmails(user, request.enabled());
        return ResponseEntity.ok(accountService.getAccount(user));
    }

    /** After Premium ends: keep the oldest items usable. Once per downgrade. */
    @PostMapping("/free-plan/keep-oldest")
    public ResponseEntity<?> keepOldest(@AuthenticationPrincipal UserEntity user) {
        planLockService.keepOldest(user);
        return ResponseEntity.ok(accountService.getAccount(user));
    }

    /** Sends a new "confirm your email" link (at most 3 an hour, see RateLimitFilter). */
    @PostMapping("/email/confirmation")
    public ResponseEntity<Void> resendConfirmation(@AuthenticationPrincipal UserEntity user) {
        emailConfirmationService.sendLink(user);
        return ResponseEntity.noContent().build();
    }

    /** Deletes the account and everything in it. The body repeats the account's email to confirm. */
    @PostMapping("/delete")
    public ResponseEntity<Void> deleteAccount(
            @Valid @RequestBody DeleteAccountRequest request,
            @AuthenticationPrincipal UserEntity user
    ) {
        accountDeletionService.delete(user, request.email());
        return ResponseEntity.noContent().build();
    }
}
