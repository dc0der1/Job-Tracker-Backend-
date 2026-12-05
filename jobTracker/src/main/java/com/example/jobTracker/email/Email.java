package com.example.jobTracker.email;

/**
 * One email to send.
 *
 * @param unsubscribeUrl page that turns these emails off; also offered to mail
 *                       apps as a one-click unsubscribe (null for none)
 */
public record Email(String to, String subject, String html, String text, String unsubscribeUrl, String oneClickUnsubscribeUrl) {}
