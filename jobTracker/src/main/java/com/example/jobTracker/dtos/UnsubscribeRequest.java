package com.example.jobTracker.dtos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** The token from a reminder email's unsubscribe link. */
public record UnsubscribeRequest(
        @NotBlank(message = "This unsubscribe link isn’t valid.")
        @Size(max = 64, message = "This unsubscribe link isn’t valid.")
        String token
) {}
