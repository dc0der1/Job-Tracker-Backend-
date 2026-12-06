package com.example.jobTracker.dtos;

import com.example.jobTracker.entities.ColumnColor;
import jakarta.validation.constraints.NotNull;

/** Body for PATCH /api/column/{id}/color. */
public record ColumnColorRequest(@NotNull(message = "Please choose a colour.") ColumnColor color) {
}
