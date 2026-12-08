package com.example.jobTracker.dtos;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

/**
 * Body for POST /api/extension/jobs: a job the extension found, the board it
 * goes on and, optionally, the column (by default the board's first "Applied" column).
 */
@Getter
@Setter
@NoArgsConstructor
public class ExtensionJobRequest extends JobDetailsRequest {

    @NotNull(message = "Board id cannot be empty")
    private UUID kanbanId;

    /** Null: the board's first column with the Applied stage (or its first column). */
    private UUID columnId;

    /** Add it even if the board already has the same job. */
    private boolean force;
}
