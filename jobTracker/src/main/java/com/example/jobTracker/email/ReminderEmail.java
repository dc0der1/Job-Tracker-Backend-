package com.example.jobTracker.email;

import com.example.jobTracker.entities.JobEntity;
import org.springframework.web.util.HtmlUtils;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/** The daily reminder email: follow-ups due and deadlines coming up. */
public final class ReminderEmail {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ENGLISH);
    private static final DateTimeFormatter SHORT = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);

    private ReminderEmail() {}

    public static Email build(
            String to,
            String username,
            List<JobEntity> followUps,
            List<JobEntity> deadlines,
            LocalDate today,
            String appUrl,
            String unsubscribeUrl,
            String oneClickUnsubscribeUrl
    ) {
        String subject = subject(followUps, deadlines, today);
        Function<JobEntity, String> boardUrl = job -> appUrl + "/dashboard/" + job.getColumn().getKanban().getId();

        StringBuilder text = new StringBuilder("Hi " + username + ",\n\n");
        StringBuilder html = new StringBuilder()
                .append("<div style=\"font-family:-apple-system,Segoe UI,Helvetica,Arial,sans-serif;color:#17171c;max-width:560px;margin:0 auto;padding:24px\">")
                .append("<p style=\"font-size:15px\">Hi ").append(esc(username)).append(",</p>");

        if (!followUps.isEmpty()) {
            text.append("Time to follow up:\n");
            html.append(heading("Time to follow up"));
            html.append("<ul style=\"padding-left:20px;margin:0 0 20px\">");
            for (JobEntity job : followUps) {
                String when = followUpWhen(job.getFollowUpDate(), today);
                text.append("- ").append(job.getPosition()).append(" at ").append(job.getCompany())
                        .append(" (").append(when).append(")\n  ").append(boardUrl.apply(job)).append("\n");
                html.append(item(job, when, boardUrl.apply(job)));
            }
            html.append("</ul>");
            text.append("\n");
        }
        if (!deadlines.isEmpty()) {
            text.append("Applications closing soon:\n");
            html.append(heading("Applications closing soon"));
            html.append("<ul style=\"padding-left:20px;margin:0 0 20px\">");
            for (JobEntity job : deadlines) {
                String when = closes(job.getDeadline(), today);
                text.append("- ").append(job.getPosition()).append(" at ").append(job.getCompany())
                        .append(" (").append(when).append(")\n  ").append(boardUrl.apply(job)).append("\n");
                html.append(item(job, when, boardUrl.apply(job)));
            }
            html.append("</ul>");
            text.append("\n");
        }

        String why = "You get this email because reminders are on in your Trackr account. "
                + "Clear a job's follow-up date or deadline to stop reminders for it.";
        text.append("Good luck!\n\n— Trackr\n\n").append(why)
                .append("\nTurn off reminder emails: ").append(unsubscribeUrl).append("\n");
        html.append("<p style=\"font-size:15px\">Good luck!<br>— Trackr</p>")
                .append("<hr style=\"border:none;border-top:1px solid #e4e4e8;margin:24px 0\">")
                .append("<p style=\"font-size:12px;color:#6b6b77\">").append(esc(why)).append(" <a href=\"")
                .append(esc(unsubscribeUrl)).append("\" style=\"color:#6b6b77\">Turn off reminder emails</a>.</p>")
                .append("</div>");

        return new Email(to, subject, html.toString(), text.toString(), unsubscribeUrl, oneClickUnsubscribeUrl);
    }

    static String subject(List<JobEntity> followUps, List<JobEntity> deadlines, LocalDate today) {
        if (followUps.size() == 1 && deadlines.isEmpty()) {
            return "Time to follow up with " + followUps.getFirst().getCompany();
        }
        if (deadlines.size() == 1 && followUps.isEmpty()) {
            JobEntity job = deadlines.getFirst();
            return job.getCompany() + "’s application " + closes(job.getDeadline(), today);
        }
        StringBuilder s = new StringBuilder();
        if (!followUps.isEmpty()) s.append(count(followUps.size(), "follow-up")).append(" due");
        if (!deadlines.isEmpty()) {
            if (!s.isEmpty()) s.append(" and ");
            s.append(count(deadlines.size(), "application")).append(" closing soon");
        }
        return s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1);
    }

    static String followUpWhen(LocalDate date, LocalDate today) {
        return date.equals(today) ? "today" : "since " + date.format(SHORT);
    }

    static String closes(LocalDate date, LocalDate today) {
        if (date.equals(today)) return "closes today";
        if (date.equals(today.plusDays(1))) return "closes tomorrow";
        return "closes on " + date.format(DAY);
    }

    private static String count(int n, String noun) {
        return n + " " + noun + (n == 1 ? "" : "s");
    }

    private static String heading(String text) {
        return "<h2 style=\"font-size:16px;margin:20px 0 8px\">" + esc(text) + "</h2>";
    }

    private static String item(JobEntity job, String when, String url) {
        return "<li style=\"font-size:15px;margin-bottom:8px\"><a href=\"" + esc(url) + "\" style=\"color:#3446d6;font-weight:600\">"
                + esc(job.getPosition()) + "</a> at " + esc(job.getCompany())
                + " <span style=\"color:#6b6b77\">(" + esc(when) + ")</span></li>";
    }

    private static String esc(String s) {
        return HtmlUtils.htmlEscape(s == null ? "" : s, "UTF-8");
    }
}
