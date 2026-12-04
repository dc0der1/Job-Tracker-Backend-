package com.example.jobTracker.controllers;

import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.services.ReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.YearMonth;

@RestController
@RequestMapping("/api/report")
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reportService;

    /** The applications made in ?month=YYYY-MM (default: last month), for Arbetsförmedlingen. Premium. */
    @GetMapping
    public ResponseEntity<?> getReport(
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month,
            @AuthenticationPrincipal UserEntity user
    ) {
        YearMonth chosen = month != null ? month : YearMonth.now().minusMonths(1);
        return ResponseEntity.ok(reportService.getReport(chosen, user));
    }
}
