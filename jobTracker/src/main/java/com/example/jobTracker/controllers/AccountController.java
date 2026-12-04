package com.example.jobTracker.controllers;

import com.example.jobTracker.dtos.FreePlanChoiceRequest;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.services.AccountService;
import com.example.jobTracker.services.PlanLockService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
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

    /** After Premium ends: keep the oldest items usable. Once per downgrade. */
    @PostMapping("/free-plan/keep-oldest")
    public ResponseEntity<?> keepOldest(@AuthenticationPrincipal UserEntity user) {
        planLockService.keepOldest(user);
        return ResponseEntity.ok(accountService.getAccount(user));
    }
}
