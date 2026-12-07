package com.example.jobTracker.dtos;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * "Send me a link to reset my password."
 *
 * @param turnstileToken from the form's Cloudflare Turnstile widget; checked by TurnstileVerifier
 */
public record ForgotPasswordRequest(
        @NotBlank(message = "Email cannot be blank")
        @Email(message = "Invalid email")
        @Size(max = 254, message = "Invalid email")
        String email,
        String turnstileToken
) {}
