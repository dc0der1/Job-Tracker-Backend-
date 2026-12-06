package com.example.jobTracker.dtos;

import com.example.jobTracker.entities.JobEntity;
import com.example.jobTracker.entities.Stage;
import com.example.jobTracker.entities.WorkMode;

import java.time.LocalDate;
import java.util.UUID;

/**
 * One job as Insights sees it. The numbers are worked out by the frontend, so
 * the board filter and groupings can change without a new API.
 *
 * @param reached the furthest stage the job got to (SAVED, APPLIED, INTERVIEW or OFFER)
 * @param stage   the stage of the column it is in now (REJECTED if it was turned down)
 */
public record InsightJobResponse(
        UUID jobId,
        UUID boardId,
        LocalDate appliedDate,
        Stage reached,
        Stage stage,
        String source,
        String location,
        WorkMode workMode
) {
    public static InsightJobResponse fromModel(JobEntity job) {
        return new InsightJobResponse(
                job.getId(),
                job.getColumn().getKanban().getId(),
                job.getAppliedDate(),
                job.reachedStage(),
                job.getColumn().effectiveStage(),
                job.getSource(),
                job.getLocation(),
                job.getWorkMode()
        );
    }
}
