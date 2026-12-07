package com.example.jobTracker.dtos;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * A message from the contact form to the support inbox.
 *
 * @param topic          BUG, REFUND, FEEDBACK, FEATURE or OTHER
 * @param email          where to answer
 * @param turnstileToken from the form's Cloudflare Turnstile widget; checked by TurnstileVerifier
 */
public record ContactRequest(
        @NotBlank(message = "Choose what your message is about")
        @Pattern(regexp = "BUG|REFUND|FEEDBACK|FEATURE|OTHER", message = "Choose what your message is about")
        String topic,

        @NotBlank(message = "Email cannot be blank")
        @Email(message = "Invalid email")
        @Size(max = 254, message = "Invalid email")
        String email,

        @NotBlank(message = "Write your message")
        @Size(max = MESSAGE_MAX, message = "Your message is too long (at most " + MESSAGE_MAX + " characters)")
        String message,

        String turnstileToken
) {
    public static final int MESSAGE_MAX = 5000;
}
