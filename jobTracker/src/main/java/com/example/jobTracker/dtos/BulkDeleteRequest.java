package com.example.jobTracker.dtos;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/** The boards, folders or files to delete in one go. */
public record BulkDeleteRequest(
        @NotEmpty(message = "Choose at least one item to delete.")
        @Size(max = 1000, message = "You can delete up to 1000 items at a time.")
        List<UUID> ids
) {}
