package com.example.jobTracker.storage;

/** File storage isn't configured, or couldn't be reached. Reported as 503. */
public class StorageUnavailableException extends RuntimeException {
    public StorageUnavailableException(String message) {
        super(message);
    }

    public StorageUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
