package com.example.jobTracker.email;

/** Sends emails. {@link ResendEmailSender} in production; replaced in tests. */
public interface EmailSender {

    /** @throws EmailException when the email couldn't be sent */
    void send(Email email);

    /** False when no email service is configured: emails are only logged. */
    boolean isEnabled();
}
