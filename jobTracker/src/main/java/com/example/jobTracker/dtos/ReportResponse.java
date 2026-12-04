package com.example.jobTracker.dtos;

import java.time.LocalDate;
import java.util.List;

/**
 * The applications made in one month, for the activity report
 * (aktivitetsrapport) to Arbetsförmedlingen.
 *
 * @param month    "2026-10"
 * @param deadline the last day to send the month's report: the 14th of the next month
 */
public record ReportResponse(
        String month,
        LocalDate deadline,
        List<ReportApplicationResponse> applications
) {}
