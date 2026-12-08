package com.example.jobTracker.exceptions;

import lombok.Getter;

import java.util.UUID;

/** The board already has this job (same link, or same company and position). */
@Getter
public class DuplicateJobException extends RuntimeException {

    private final UUID jobId;

    public DuplicateJobException(String message, UUID jobId) {
        super(message);
        this.jobId = jobId;
    }
}
