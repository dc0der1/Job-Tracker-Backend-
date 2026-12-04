package com.example.jobTracker.exceptions;

/** The sign-up's human check (Turnstile) was missing or didn't pass. Reported as 400 {"captcha": message}. */
public class CaptchaException extends RuntimeException {
    public CaptchaException(String message) {
        super(message);
    }
}
