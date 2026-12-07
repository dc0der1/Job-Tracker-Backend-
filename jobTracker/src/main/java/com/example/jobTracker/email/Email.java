package com.example.jobTracker.email;

/**
 * One email to send.
 *
 * @param unsubscribeUrl page that turns these emails off; also offered to mail
 *                       apps as a one-click unsubscribe (null for none)
 * @param replyTo        where replies go; null for the support inbox
 */
public record Email(String to, String subject, String html, String text, String unsubscribeUrl,
                    String oneClickUnsubscribeUrl, String replyTo) {

    public Email(String to, String subject, String html, String text, String unsubscribeUrl, String oneClickUnsubscribeUrl) {
        this(to, subject, html, text, unsubscribeUrl, oneClickUnsubscribeUrl, null);
    }
}
