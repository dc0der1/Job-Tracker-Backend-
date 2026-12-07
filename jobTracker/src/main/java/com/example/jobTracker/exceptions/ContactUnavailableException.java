package com.example.jobTracker.exceptions;

/** The contact form's message couldn't be emailed. */
public class ContactUnavailableException extends RuntimeException {
    public ContactUnavailableException(String message) {
        super(message);
    }
}
