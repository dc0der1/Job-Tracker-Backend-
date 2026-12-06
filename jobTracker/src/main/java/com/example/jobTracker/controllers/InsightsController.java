package com.example.jobTracker.controllers;

import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.services.InsightsService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/insights")
@RequiredArgsConstructor
public class InsightsController {

    private final InsightsService insightsService;

    /** The user's boards and every job on them, for the Insights page. Premium. */
    @GetMapping
    public ResponseEntity<?> getInsights(@AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.ok(insightsService.getInsights(user));
    }
}
