package com.example.jobTracker.controllers;

import com.example.jobTracker.dtos.UnsubscribeRequest;
import com.example.jobTracker.services.ReminderService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;

@RestController
public class ReminderController {

    public static final String RUN_PATH = "/api/internal/reminders/run";
    public static final String CRON_SECRET_HEADER = "X-Cron-Secret";

    private final ReminderService reminderService;
    private final byte[] cronSecret;

    public ReminderController(ReminderService reminderService, @Value("${reminders.cron-secret:}") String cronSecret) {
        this.reminderService = reminderService;
        this.cronSecret = cronSecret == null || cronSecret.isBlank() ? null : cronSecret.getBytes(StandardCharsets.UTF_8);
    }

    /**
     * Sends the day's reminder emails. Called once a day by Cloud Scheduler with
     * the shared secret; safe to call again (nothing is sent twice).
     */
    @PostMapping(RUN_PATH)
    public ResponseEntity<?> run(@RequestHeader(value = CRON_SECRET_HEADER, required = false) String secret) {
        if (cronSecret == null) return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
        if (secret == null || !MessageDigest.isEqual(secret.getBytes(StandardCharsets.UTF_8), cronSecret)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        ReminderService.RunResult result = reminderService.sendDueReminders();
        return ResponseEntity.ok(Map.of("sent", result.sent(), "failed", result.failed()));
    }

    /** From the unsubscribe link in a reminder email; no login needed. */
    @PostMapping("/api/reminders/unsubscribe")
    public ResponseEntity<?> unsubscribe(@Valid @RequestBody UnsubscribeRequest request) {
        if (!reminderService.unsubscribe(request.token())) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("token", ReminderService.UNKNOWN_LINK));
        }
        return ResponseEntity.ok(Map.of("message", ReminderService.UNSUBSCRIBED));
    }
}
