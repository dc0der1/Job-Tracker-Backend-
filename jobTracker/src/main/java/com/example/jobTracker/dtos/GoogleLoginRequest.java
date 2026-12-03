package com.example.jobTracker.dtos;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Sent by the frontend after Google redirected back to it: the ID token it got
 * from Google's token endpoint, and the nonce it put in the authorization
 * request (the token must carry the same nonce).
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class GoogleLoginRequest {

    @NotBlank(message = "ID token cannot be empty")
    private String idToken;

    @NotBlank(message = "Nonce cannot be empty")
    private String nonce;
}
