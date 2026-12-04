package com.example.jobTracker.services;

import com.example.jobTracker.dtos.ReportApplicationResponse;
import com.example.jobTracker.dtos.ReportResponse;
import com.example.jobTracker.entities.Plan;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.exceptions.PremiumRequiredException;
import com.example.jobTracker.repositories.IJobRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.YearMonth;

/** The monthly application report for Arbetsförmedlingen (Premium). */
@Service
@RequiredArgsConstructor
public class ReportService {

    public static final String PREMIUM_ONLY = "The report for Arbetsförmedlingen is part of Premium.";

    /** Arbetsförmedlingen wants each month's report by the 14th of the next month. */
    public static final int DEADLINE_DAY = 14;

    private final IJobRepository jobRepository;

    /** Every application with an applied date in the month, across all of the user's boards. */
    @Transactional(readOnly = true)
    public ReportResponse getReport(YearMonth month, UserEntity user) {
        if (user.currentPlan() != Plan.PREMIUM) throw new PremiumRequiredException(PREMIUM_ONLY);
        return new ReportResponse(
                month.toString(),
                month.plusMonths(1).atDay(DEADLINE_DAY),
                jobRepository.findAppliedBetween(user.getId(), month.atDay(1), month.atEndOfMonth()).stream()
                        .map(ReportApplicationResponse::fromModel)
                        .toList()
        );
    }
}
