package com.example.jobTracker.email;

import com.example.jobTracker.entities.JobEntity;
import org.springframework.web.util.HtmlUtils;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * The daily reminder email: follow-ups due and deadlines coming up.
 *
 * <p>Styled like the website (same colours, logo and font), with a dark
 * version for mail apps that support {@code prefers-color-scheme}. Email apps
 * only reliably understand tables and inline styles, so the layout uses those;
 * the stylesheet only adds the dark colours.
 */
public final class ReminderEmail {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ENGLISH);
    private static final DateTimeFormatter SHORT = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);
    private static final DateTimeFormatter PILL_DAY = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH);

    // The website's light theme (globals.css).
    private static final String INK = "#16181d", MUTED = "#5e6370", SURFACE = "#ffffff", BG = "#f6f4ef",
            BORDER = "#e4e1d8", ACCENT = "#2f4bd6";
    private static final String FONT = "'Plus Jakarta Sans',-apple-system,BlinkMacSystemFont,'Segoe UI',Helvetica,Arial,sans-serif";

    /** Same palette and hashing as badgeColor() in the frontend, so a company keeps its colour. */
    private static final String[] BADGE_COLORS = {"#1db954", "#e4572e", "#0a54c2", "#1f2a44", "#c48a00", "#0a7cff", "#7c4dff", "#00897b", "#d81b60"};

    private enum Pill {
        FOLLOW_UP("pill-follow", "#d8f0e2", "#1d5c3a"),
        SOON("pill-soon", "#fcebc9", "#7a5300"),
        URGENT("pill-urgent", "#fbe3e0", "#c2362b");

        final String css, background, color;

        Pill(String css, String background, String color) {
            this.css = css;
            this.background = background;
            this.color = color;
        }
    }

    private static final String STYLE = """
            body{margin:0;padding:0;width:100%!important;-webkit-text-size-adjust:100%}
            a{text-decoration:none}
            @media (prefers-color-scheme: dark){
              .bg{background:#121317!important}
              .card{background:#1b1d22!important;border-color:#30333b!important}
              .row{border-color:#30333b!important}
              .ink{color:#edece8!important}
              .muted{color:#9a9fab!important}
              .accent{color:#8c9dff!important}
              .rule{border-color:#30333b!important}
              .btn{background:#edece8!important}
              .btn a{color:#121317!important}
              .pill-follow{background:#1d3f2e!important;color:#9fd9b8!important}
              .pill-soon{background:#4b3b1b!important;color:#f2cf8a!important}
              .pill-urgent{background:#3d211e!important;color:#f2766b!important}
              .logo-for-light{display:none!important}
              .logo-for-dark{display:inline-block!important}
            }
            """;

    private ReminderEmail() {}

    public static Email build(
            String to,
            String username,
            List<JobEntity> followUps,
            List<JobEntity> deadlines,
            LocalDate today,
            String appUrl,
            String unsubscribeUrl,
            String oneClickUnsubscribeUrl,
            String supportEmail
    ) {
        String subject = subject(followUps, deadlines, today);
        return new Email(to, subject,
                html(subject, username, followUps, deadlines, today, appUrl, unsubscribeUrl, supportEmail),
                text(username, followUps, deadlines, today, appUrl, unsubscribeUrl, supportEmail),
                unsubscribeUrl, oneClickUnsubscribeUrl);
    }

    // ---------- Plain text (for mail apps that don't show HTML) ----------

    private static String text(String username, List<JobEntity> followUps, List<JobEntity> deadlines,
                               LocalDate today, String appUrl, String unsubscribeUrl, String supportEmail) {
        StringBuilder text = new StringBuilder("Hi " + username + ",\n\n");
        if (!followUps.isEmpty()) {
            text.append("Time to follow up:\n");
            for (JobEntity job : followUps) {
                text.append("- ").append(job.getPosition()).append(" at ").append(job.getCompany())
                        .append(" (").append(followUpWhen(job.getFollowUpDate(), today)).append(")\n  ")
                        .append(boardUrl(appUrl, job)).append("\n");
            }
            text.append("\n");
        }
        if (!deadlines.isEmpty()) {
            text.append("Applications closing soon:\n");
            for (JobEntity job : deadlines) {
                text.append("- ").append(job.getPosition()).append(" at ").append(job.getCompany())
                        .append(" (").append(closes(job.getDeadline(), today)).append(")\n  ")
                        .append(boardUrl(appUrl, job)).append("\n");
            }
            text.append("\n");
        }
        text.append("Good luck!\n\n— Trackr\n\n").append(WHY);
        if (hasSupport(supportEmail)) text.append("\n").append(questions(supportEmail));
        return text.append("\nTurn off reminder emails: ").append(unsubscribeUrl).append("\n").toString();
    }

    private static boolean hasSupport(String supportEmail) {
        return supportEmail != null && !supportEmail.isBlank();
    }

    private static String questions(String supportEmail) {
        return "Questions? Reply to this email or write to " + supportEmail + ".";
    }

    private static final String WHY = "You get this email because reminders are on in your Trackr account. "
            + "Clear a job's follow-up date or deadline to stop reminders for it.";

    // ---------- HTML ----------

    private static String html(String subject, String username, List<JobEntity> followUps, List<JobEntity> deadlines,
                               LocalDate today, String appUrl, String unsubscribeUrl, String supportEmail) {
        StringBuilder rows = new StringBuilder();
        if (!followUps.isEmpty()) {
            rows.append(sectionLabel("Follow up"));
            for (JobEntity job : followUps) {
                rows.append(jobRow(job, appUrl, followUpPill(job.getFollowUpDate(), today), Pill.FOLLOW_UP));
            }
            rows.append("""
                    <tr><td class="muted" style="padding:2px 0 8px;font-size:13px;line-height:1.5;color:%s">
                    A short, friendly note to the recruiter is often enough to keep your application in mind.
                    </td></tr>""".formatted(MUTED));
        }
        if (!deadlines.isEmpty()) {
            rows.append(sectionLabel("Closing soon"));
            for (JobEntity job : deadlines) {
                LocalDate deadline = job.getDeadline();
                Pill pill = deadline.isAfter(today.plusDays(1)) ? Pill.SOON : Pill.URGENT;
                rows.append(jobRow(job, appUrl, deadlinePill(deadline, today), pill));
            }
        }

        String logo = esc(appUrl + "/email/logo-mark.png");
        String logoForDark = esc(appUrl + "/email/logo-mark-light.png");

        return """
                <!DOCTYPE html>
                <html lang="en">
                <head>
                <meta charset="utf-8">
                <meta name="viewport" content="width=device-width,initial-scale=1">
                <meta name="color-scheme" content="light dark">
                <meta name="supported-color-schemes" content="light dark">
                <title>%1$s</title>
                <link href="https://fonts.googleapis.com/css2?family=Plus+Jakarta+Sans:wght@400;600;700;800&display=swap" rel="stylesheet">
                <style>%2$s</style>
                </head>
                <body class="bg" style="margin:0;padding:0;background:%3$s">
                <div style="display:none;max-height:0;overflow:hidden;opacity:0">%4$s</div>
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" border="0" class="bg" style="background:%3$s">
                <tr><td align="center" style="padding:32px 16px">
                  <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" border="0" style="max-width:560px;font-family:%5$s">
                    <tr><td style="padding:0 4px 20px">
                      <a href="%6$s" style="text-decoration:none">
                        <img class="logo-for-light" src="%7$s" width="28" height="28" alt="" style="display:inline-block;vertical-align:middle;border:0">
                        <img class="logo-for-dark" src="%8$s" width="28" height="28" alt="" style="display:none;vertical-align:middle;border:0;mso-hide:all">
                        <span class="ink" style="vertical-align:middle;margin-left:8px;font-size:20px;font-weight:800;letter-spacing:-0.4px;color:%9$s">Trackr</span>
                      </a>
                    </td></tr>
                    <tr><td class="card" style="background:%10$s;border:1px solid %11$s;border-radius:20px;padding:28px 24px">
                      <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" border="0">
                        <tr><td class="ink" style="font-size:22px;font-weight:700;letter-spacing:-0.3px;line-height:1.3;color:%9$s">Hi %12$s,</td></tr>
                        <tr><td class="muted" style="padding:6px 0 8px;font-size:15px;line-height:1.5;color:%13$s">%14$s</td></tr>
                        %15$s
                        <tr><td style="padding:16px 0 0">
                          <table role="presentation" cellpadding="0" cellspacing="0" border="0"><tr>
                            <td class="btn" style="background:%9$s;border-radius:10px">
                              <a href="%16$s" style="display:inline-block;padding:12px 20px;font-size:15px;font-weight:600;color:#ffffff;text-decoration:none">Open your boards</a>
                            </td>
                          </tr></table>
                        </td></tr>
                      </table>
                    </td></tr>
                    <tr><td class="muted" style="padding:20px 8px 0;font-size:12px;line-height:1.6;color:%13$s;text-align:center">
                      %17$s<br>
                      %20$s
                      <a class="accent" href="%18$s" style="color:%19$s;font-weight:600;text-decoration:none">Turn off reminder emails</a>
                    </td></tr>
                  </table>
                </td></tr>
                </table>
                </body>
                </html>
                """.formatted(
                esc(subject), STYLE, BG, esc(summary(followUps, deadlines)), FONT,
                esc(appUrl + "/dashboard"), logo, logoForDark, INK, SURFACE, BORDER,
                esc(username), MUTED, esc(summary(followUps, deadlines)), rows,
                esc(appUrl + "/dashboard"), esc(WHY), esc(unsubscribeUrl), ACCENT,
                hasSupport(supportEmail)
                        ? "Questions? Reply to this email or write to <a class=\"accent\" href=\"mailto:%1$s\" style=\"color:%2$s;text-decoration:none\">%1$s</a>.<br>"
                                .formatted(esc(supportEmail), ACCENT)
                        : "");
    }

    private static String sectionLabel(String label) {
        return """
                <tr><td class="muted" style="padding:18px 0 10px;font-size:11px;font-weight:700;letter-spacing:0.88px;text-transform:uppercase;color:%s">%s</td></tr>"""
                .formatted(MUTED, esc(label));
    }

    /** A job like the cards on the board: the company's coloured initial, company and board, the position, and a pill under it. */
    private static String jobRow(JobEntity job, String appUrl, String pillText, Pill pill) {
        String company = job.getCompany() == null ? "" : job.getCompany().trim();
        String initial = company.isEmpty() ? "?" : company.substring(0, company.offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT);
        String board = job.getColumn().getKanban().getKanbanTitle();
        return """
                <tr><td style="padding:0 0 10px">
                  <a href="%1$s" style="display:block;text-decoration:none">
                  <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" border="0" class="row" style="border:1px solid %2$s;border-radius:12px">
                    <tr>
                      <td width="30" valign="top" style="width:30px;padding:14px 0 14px 14px">
                        <div style="width:30px;height:30px;border-radius:7px;background:%3$s;color:#ffffff;font-size:13px;font-weight:700;line-height:30px;text-align:center">%4$s</div>
                      </td>
                      <td valign="top" style="padding:12px 14px 14px 12px">
                        <div class="muted" style="font-size:13px;line-height:1.5;color:%5$s">%6$s</div>
                        <div class="ink" style="font-size:15px;font-weight:600;line-height:1.4;color:%7$s">%8$s</div>
                        <div style="padding-top:8px"><span class="%9$s" style="display:inline-block;border-radius:999px;padding:3px 10px;font-size:12px;font-weight:600;background:%10$s;color:%11$s">%12$s</span></div>
                      </td>
                    </tr>
                  </table>
                  </a>
                </td></tr>"""
                .formatted(esc(boardUrl(appUrl, job)), BORDER, badgeColor(company), esc(initial), MUTED,
                        esc(board == null || board.isBlank() ? company : company + " · " + board), INK,
                        esc(job.getPosition()), pill.css, pill.background, pill.color, esc(pillText));
    }

    // ---------- Wording ----------

    static String subject(List<JobEntity> followUps, List<JobEntity> deadlines, LocalDate today) {
        if (followUps.size() == 1 && deadlines.isEmpty()) {
            return "Time to follow up with " + followUps.getFirst().getCompany();
        }
        if (deadlines.size() == 1 && followUps.isEmpty()) {
            JobEntity job = deadlines.getFirst();
            return job.getCompany() + "’s application " + closes(job.getDeadline(), today);
        }
        String s = summaryParts(followUps, deadlines);
        return s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1);
    }

    /** "You have 2 follow-ups due and 1 application closing soon." */
    private static String summary(List<JobEntity> followUps, List<JobEntity> deadlines) {
        return "You have " + summaryParts(followUps, deadlines) + ".";
    }

    private static String summaryParts(List<JobEntity> followUps, List<JobEntity> deadlines) {
        StringBuilder s = new StringBuilder();
        if (!followUps.isEmpty()) s.append(count(followUps.size(), "follow-up")).append(" due");
        if (!deadlines.isEmpty()) {
            if (!s.isEmpty()) s.append(" and ");
            s.append(count(deadlines.size(), "application")).append(" closing soon");
        }
        return s.toString();
    }

    static String followUpWhen(LocalDate date, LocalDate today) {
        return date.equals(today) ? "today" : "since " + date.format(SHORT);
    }

    private static String followUpPill(LocalDate date, LocalDate today) {
        return date.equals(today) ? "Today" : "Since " + date.format(SHORT);
    }

    static String closes(LocalDate date, LocalDate today) {
        if (date.equals(today)) return "closes today";
        if (date.equals(today.plusDays(1))) return "closes tomorrow";
        return "closes on " + date.format(DAY);
    }

    private static String deadlinePill(LocalDate date, LocalDate today) {
        if (date.equals(today)) return "Closes today";
        if (date.equals(today.plusDays(1))) return "Closes tomorrow";
        return "Closes " + date.format(PILL_DAY);
    }

    private static String count(int n, String noun) {
        return n + " " + noun + (n == 1 ? "" : "s");
    }

    private static String boardUrl(String appUrl, JobEntity job) {
        return appUrl + "/dashboard/" + job.getColumn().getKanban().getId();
    }

    /** Same as the frontend's badgeColor(): Java's int overflow matches JavaScript's `| 0`. */
    static String badgeColor(String company) {
        int hash = 0;
        String lower = company.trim().toLowerCase(Locale.ROOT);
        for (int i = 0; i < lower.length(); ) {
            int codePoint = lower.codePointAt(i);
            hash = hash * 31 + Character.toChars(codePoint)[0];
            i += Character.charCount(codePoint);
        }
        return BADGE_COLORS[(int) (Math.abs((long) hash) % BADGE_COLORS.length)];
    }

    private static String esc(String s) {
        return HtmlUtils.htmlEscape(s == null ? "" : s, "UTF-8");
    }
}
