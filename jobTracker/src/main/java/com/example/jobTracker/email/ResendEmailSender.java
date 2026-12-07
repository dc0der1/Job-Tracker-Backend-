package com.example.jobTracker.email;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Sends email through Resend's HTTP API (https://resend.com/docs/api-reference/emails/send-email).
 * Without an API key (local development) emails are written to the log instead.
 */
@Slf4j
@Component
public class ResendEmailSender implements EmailSender {

    private final String apiKey;
    private final String from;
    private final String replyTo;
    private final RestClient client;

    public ResendEmailSender(
            @Value("${email.resend-api-key:}") String apiKey,
            @Value("${email.from:Trackr <reminders@example.com>}") String from,
            @Value("${email.support:}") String replyTo,
            @Value("${email.resend-url:https://api.resend.com}") String baseUrl
    ) {
        this.apiKey = apiKey;
        this.from = from;
        this.replyTo = replyTo;
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        factory.setReadTimeout(Duration.ofSeconds(15));
        this.client = RestClient.builder().requestFactory(factory).baseUrl(baseUrl).build();
        if (!isEnabled()) log.warn("Email isn't configured (RESEND_API_KEY): reminder emails are only logged.");
    }

    @Override
    public boolean isEnabled() {
        return apiKey != null && !apiKey.isBlank();
    }

    @Override
    public void send(Email email) {
        if (!isEnabled()) {
            log.info("Email not sent (no RESEND_API_KEY). To: {} | Subject: {}\n{}", email.to(), email.subject(), email.text());
            return;
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("from", from);
        body.put("to", List.of(email.to()));
        body.put("subject", email.subject());
        body.put("html", email.html());
        body.put("text", email.text());
        // Replies go to the support inbox (or the email's own reply-to), not to the sending-only address.
        String replyAddress = email.replyTo() != null ? email.replyTo() : replyTo;
        if (replyAddress != null && !replyAddress.isBlank()) body.put("reply_to", replyAddress);
        if (email.oneClickUnsubscribeUrl() != null) {
            // Lets mail apps (Gmail, Outlook…) show their own "Unsubscribe" button.
            body.put("headers", Map.of(
                    "List-Unsubscribe", "<" + email.oneClickUnsubscribeUrl() + ">",
                    "List-Unsubscribe-Post", "List-Unsubscribe=One-Click"));
        }
        try {
            client.post()
                    .uri("/emails")
                    .header("Authorization", "Bearer " + apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException e) {
            throw new EmailException("Resend refused or couldn't be reached: " + e.getMessage());
        }
    }
}
