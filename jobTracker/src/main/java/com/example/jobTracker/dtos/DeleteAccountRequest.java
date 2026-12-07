package com.example.jobTracker.dtos;

import jakarta.validation.constraints.Size;

/** The account's email, typed again to confirm deleting the account. */
public record DeleteAccountRequest(@Size(max = 320) String email) {}
