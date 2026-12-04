package com.example.jobTracker.exceptions;

/**
 * The item exists but is locked because it's beyond the free plan's limits.
 * Reported as 423 {locked: message}; not 403, which the frontend treats as a
 * signed-out session.
 */
public class LockedException extends RuntimeException {

    public static final String BOARD = "This board is locked on the free plan. Upgrade to Premium to use it again, or delete it.";
    public static final String FOLDER = "This folder is locked on the free plan. Upgrade to Premium to use it again, or delete it.";
    public static final String FILE = "This file is locked on the free plan. Upgrade to Premium to use it again, or delete it.";

    public LockedException(String message) {
        super(message);
    }
}
