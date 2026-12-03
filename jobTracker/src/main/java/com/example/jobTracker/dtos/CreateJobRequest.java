package com.example.jobTracker.dtos;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

/** Body for POST /api/job/create: the job's details plus the column it starts in. */
@Getter
@Setter
@NoArgsConstructor
public class CreateJobRequest extends JobDetailsRequest {

    @NotNull(message = "Column id cannot be empty")
    private UUID columnId;
}
