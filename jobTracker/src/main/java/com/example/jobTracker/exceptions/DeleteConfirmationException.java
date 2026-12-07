package com.example.jobTracker.exceptions;

/** "Delete my account" wasn't confirmed with the account's email. */
public class DeleteConfirmationException extends RuntimeException {
    public DeleteConfirmationException(String message) {
        super(message);
    }
}
