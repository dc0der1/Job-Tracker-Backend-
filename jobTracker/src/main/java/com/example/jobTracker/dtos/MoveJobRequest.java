package com.example.jobTracker.dtos;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

/**
 * Body for PATCH /api/job/{id}/move: the column the job should end up in
 * (its current one or another on the same board) and its index there,
 * counted from 0 at the top. An index past the end puts it last.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class MoveJobRequest {

    @NotNull(message = "Column id cannot be empty")
    private UUID columnId;

    @NotNull(message = "Index cannot be empty")
    @Min(value = 0, message = "Index cannot be negative")
    private Integer index;
}
