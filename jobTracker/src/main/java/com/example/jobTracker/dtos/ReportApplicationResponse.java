package com.example.jobTracker.dtos;

import com.example.jobTracker.entities.JobEntity;
import com.example.jobTracker.entities.WorkMode;

import java.time.LocalDate;
import java.util.UUID;

/**
 * One application in the monthly report for Arbetsförmedlingen.
 *
 * @param source how the user applied or found the job, e.g. a Platsbanken link
 * @param board  the board it's on, to tell job searches apart
 */
public record ReportApplicationResponse(
        UUID jobId,
        LocalDate appliedDate,
        String company,
        String position,
        String location,
        WorkMode workMode,
        String source,
        String board
) {
    public static ReportApplicationResponse fromModel(JobEntity job) {
        return new ReportApplicationResponse(
                job.getId(),
                job.getAppliedDate(),
                job.getCompany(),
                job.getPosition(),
                job.getLocation(),
                job.getWorkMode(),
                job.getSource(),
                job.getColumn().getKanban().getKanbanTitle()
        );
    }
}
