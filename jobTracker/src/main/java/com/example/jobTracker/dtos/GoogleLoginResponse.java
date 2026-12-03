package com.example.jobTracker.dtos;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
@AllArgsConstructor
public class GoogleLoginResponse {

    private String token;
    private UUID userId;
    /** True when this sign-in created the account. */
    private boolean newUser;
}
