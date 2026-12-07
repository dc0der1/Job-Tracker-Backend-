package com.example.jobTracker.dtos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** The token from the "confirm your email" link. */
public record ConfirmEmailRequest(
        @NotBlank(message = "This confirmation link is incomplete. Please open it from the email again.")
        @Size(max = 200, message = "This confirmation link is incomplete. Please open it from the email again.")
        String token
) {}
