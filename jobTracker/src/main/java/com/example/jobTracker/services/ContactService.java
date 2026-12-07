package com.example.jobTracker.services;

import com.example.jobTracker.dtos.ContactRequest;
import com.example.jobTracker.email.Email;
import com.example.jobTracker.email.EmailException;
import com.example.jobTracker.email.EmailSender;
import com.example.jobTracker.exceptions.ContactUnavailableException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * The contact form: emails the message to the support inbox, with the
 * sender's address as reply-to so answering is just "Reply". Nothing is
 * stored; the email is the only copy.
 */
@Slf4j
@Service
public class ContactService {

    static final Map<String, String> TOPICS = Map.of(
            "BUG", "Bug report",
            "REFUND", "Refund",
            "FEEDBACK", "Feedback",
            "FEATURE", "Feature request",
            "OTHER", "Other");

    private final EmailSender emailSender;
    private final String supportEmail;

    public ContactService(EmailSender emailSender, @Value("${email.support:}") String supportEmail) {
        this.emailSender = emailSender;
        this.supportEmail = supportEmail;
    }

    public void send(ContactRequest request) {
        if (supportEmail == null || supportEmail.isBlank()) {
            throw new ContactUnavailableException(unavailable());
        }
        String topic = TOPICS.get(request.topic());
        String from = oneLine(request.email().trim());
        String message = request.message().trim();
        String subject = "[Trackr] " + topic + " from " + from;

        String text = "Topic: " + topic + "\nFrom: " + from + "\n\n" + message
                + "\n\n— Sent with the contact form on Trackr. Reply to answer " + from + ".\n";
        String html = """
                <div style="font-family:-apple-system,Segoe UI,Roboto,Helvetica,Arial,sans-serif;font-size:15px;line-height:1.55;color:#17171c">
                <p style="margin:0 0 4px"><b>Topic:</b> %s</p>
                <p style="margin:0 0 16px"><b>From:</b> %s</p>
                <div style="white-space:pre-wrap;border-left:3px solid #d8d6cf;padding:4px 0 4px 12px">%s</div>
                <p style="margin:16px 0 0;font-size:12px;color:#6b6b73">Sent with the contact form on Trackr. Reply to answer %s.</p>
                </div>""".formatted(esc(topic), esc(from), esc(message), esc(from));

        try {
            emailSender.send(new Email(supportEmail, subject, html, text, null, null, from));
        } catch (EmailException e) {
            log.error("Couldn't send a contact message: {}", e.getMessage());
            throw new ContactUnavailableException(unavailable());
        }
    }

    private String unavailable() {
        return "We couldn’t send your message right now. Please try again in a moment"
                + (supportEmail == null || supportEmail.isBlank() ? "." : ", or email us at " + supportEmail + ".");
    }

    private static String oneLine(String s) {
        return s.replaceAll("[\\r\\n]+", " ");
    }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
