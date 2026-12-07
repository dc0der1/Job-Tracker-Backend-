package com.example.jobTracker.billing;

/**
 * Stripe refused a call or couldn't be reached. When Stripe refused it, the
 * error's code and parameter are kept (e.g. "resource_missing" on "customer").
 */
public class StripeException extends RuntimeException {

    private final String code;
    private final String param;

    public StripeException(String message, Throwable cause) {
        this(message, cause, null, null);
    }

    public StripeException(String message) {
        this(message, null, null, null);
    }

    public StripeException(String message, Throwable cause, String code, String param) {
        super(message, cause);
        this.code = code;
        this.param = param;
    }

    /**
     * Whether Stripe doesn't know the object passed as {@code param}, e.g. a
     * customer saved under another key (test mode, before going live).
     */
    /** Stripe doesn't have the object asked for (whatever the parameter). */
    public boolean isResourceMissing() {
        return "resource_missing".equals(code);
    }

    public boolean isMissing(String param) {
        return "resource_missing".equals(code) && param.equals(this.param);
    }
}
