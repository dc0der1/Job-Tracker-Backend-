package com.example.jobTracker.billing;

import lombok.Getter;

/** A billing request that can't go ahead, with the HTTP status to answer with. */
@Getter
public class BillingException extends RuntimeException {
    private final int status;

    public BillingException(int status, String message) {
        super(message);
        this.status = status;
    }
}
