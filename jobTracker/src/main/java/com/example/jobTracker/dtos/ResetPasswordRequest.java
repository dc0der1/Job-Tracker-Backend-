package com.example.jobTracker.dtos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** A new password, with the token from the reset link. Same password rules as sign-up. */
public record ResetPasswordRequest(
        @NotBlank(message = "This reset link is incomplete. Please open it from the email again.")
        @Size(max = 200, message = "This reset link is incomplete. Please open it from the email again.")
        String token,

        @NotBlank(message = "Password cannot be empty")
        @Pattern(regexp = CreateUserRequest.PASSWORD_PATTERN, message = CreateUserRequest.PASSWORD_MESSAGE)
        String password
) {}
