package com.example.jobTracker.dtos;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Body for PATCH /api/column/{id}/position: where the column should end up,
 * counted from 0 at the left of the board. A position past the end moves the
 * column to the end.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class MoveColumnRequest {

    @NotNull(message = "Position cannot be empty")
    @Min(value = 0, message = "Position cannot be negative")
    private Integer position;
}
