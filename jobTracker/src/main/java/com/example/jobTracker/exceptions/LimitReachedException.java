package com.example.jobTracker.exceptions;

import lombok.Getter;

/**
 * The account has reached one of its limits (files, storage, folders).
 * Reported as 400 {field: message}, like other input problems.
 */
@Getter
public class LimitReachedException extends RuntimeException {
    private final String field;

    public LimitReachedException(String field, String message) {
        super(message);
        this.field = field;
    }
}
