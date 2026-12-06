package com.example.jobTracker.dtos;

import com.example.jobTracker.entities.Stage;
import jakarta.validation.constraints.NotNull;

/** Body for PATCH /api/column/{id}/stage. */
public record ColumnStageRequest(@NotNull(message = "Please choose a stage.") Stage stage) {
}
