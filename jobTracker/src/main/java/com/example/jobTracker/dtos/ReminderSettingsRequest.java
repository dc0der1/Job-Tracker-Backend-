package com.example.jobTracker.dtos;

import jakarta.validation.constraints.NotNull;

/** Turns follow-up and deadline reminder emails on or off. */
public record ReminderSettingsRequest(@NotNull(message = "Choose whether you want reminder emails.") Boolean enabled) {}
