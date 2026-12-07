package com.example.jobTracker.email;

import static com.example.jobTracker.email.ReminderEmail.*;

/**
 * Emails about the account itself: the "reset your password" link, the note
 * for accounts that sign in with Google, and "your password was changed".
 * Same look as the reminder emails (see {@link ReminderEmail}).
 */
public final class AccountEmail {

    private AccountEmail() {}

    /** The link that lets the user choose a new password. */
    public static Email resetLink(String to, String username, String resetUrl, int validMinutes, String appUrl, String supportEmail) {
        String subject = "Reset your Trackr password";
        String intro = "Someone (hopefully you) asked to reset the password for your Trackr account. "
                + "Choose a new one with the button below. The link works once, for " + validMinutes + " minutes.";
        String ignore = "If you didn’t ask for this, you can ignore this email: your password stays the same.";
        return build(to, subject, username, appUrl, supportEmail,
                new String[]{intro, ignore}, "Choose a new password", resetUrl);
    }

    /** Asked to reset the password of an account that has none: it signs in with Google. */
    public static Email signsInWithGoogle(String to, String username, String appUrl, String supportEmail) {
        String subject = "How to sign in to Trackr";
        String intro = "Someone (hopefully you) asked to reset the password for your Trackr account. "
                + "Your account doesn’t have a password: you sign in with Google.";
        String how = "On the login page, choose “Continue with Google” and pick this email address.";
        return build(to, subject, username, appUrl, supportEmail,
                new String[]{intro, how}, "Go to the login page", appUrl + "/login");
    }

    /** Sent after signing up with a password: proves the address belongs to the user. */
    public static Email confirmEmail(String to, String username, String confirmUrl, String appUrl, String supportEmail) {
        String subject = "Confirm your email for Trackr";
        String intro = "Welcome to Trackr! Please confirm that this is your email address, so we can send you "
                + "reminders and help you get back in if you forget your password.";
        String ignore = "If you didn’t sign up for Trackr, you can ignore this email.";
        return build(to, subject, username, appUrl, supportEmail,
                new String[]{intro, ignore}, "Confirm my email", confirmUrl);
    }

    /** Sent after the account was deleted, so the owner notices if it wasn't them. */
    public static Email accountDeleted(String to, String username, String appUrl, String supportEmail) {
        String subject = "Your Trackr account was deleted";
        String intro = "Your Trackr account has been deleted, with all of its boards, jobs, folders and files. "
                + "If you had Premium, the subscription was cancelled and you won’t be charged again.";
        String notYou = "If you didn’t do this"
                + (blank(supportEmail) ? ", please contact us." : ", write to us right away at " + supportEmail + ".")
                + " You’re always welcome back.";
        return build(to, subject, username, appUrl, supportEmail,
                new String[]{intro, notYou}, "Go to Trackr", appUrl);
    }

    /** Sent after the password was changed, so the owner notices if it wasn't them. */
    public static Email passwordChanged(String to, String username, String appUrl, String supportEmail) {
        String subject = "Your Trackr password was changed";
        String intro = "The password for your Trackr account was just changed, and you were logged out on your other devices.";
        String notYou = "If you didn’t do this, reset your password right away with “Forgot password?” on the login page"
                + (blank(supportEmail) ? "." : ", and let us know at " + supportEmail + ".");
        return build(to, subject, username, appUrl, supportEmail,
                new String[]{intro, notYou}, "Log in", appUrl + "/login");
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    private static Email build(String to, String subject, String username, String appUrl, String supportEmail,
                               String[] paragraphs, String buttonLabel, String buttonUrl) {
        return new Email(to, subject,
                html(subject, username, appUrl, supportEmail, paragraphs, buttonLabel, buttonUrl),
                text(username, supportEmail, paragraphs, buttonLabel, buttonUrl),
                null, null);
    }

    private static String text(String username, String supportEmail, String[] paragraphs, String buttonLabel, String buttonUrl) {
        StringBuilder text = new StringBuilder("Hi " + username + ",\n\n");
        text.append(paragraphs[0]).append("\n\n")
                .append(buttonLabel).append(": ").append(buttonUrl).append("\n\n");
        for (int i = 1; i < paragraphs.length; i++) text.append(paragraphs[i]).append("\n\n");
        text.append("— Trackr\n");
        if (!blank(supportEmail)) text.append("\nQuestions? Reply to this email or write to ").append(supportEmail).append(".\n");
        return text.toString();
    }

    private static String html(String subject, String username, String appUrl, String supportEmail,
                               String[] paragraphs, String buttonLabel, String buttonUrl) {
        StringBuilder after = new StringBuilder();
        for (int i = 1; i < paragraphs.length; i++) {
            after.append("""
                    <tr><td class="muted" style="padding:16px 0 0;font-size:14px;line-height:1.55;color:%s">%s</td></tr>"""
                    .formatted(MUTED, esc(paragraphs[i])));
        }
        String support = blank(supportEmail) ? "" : """
                Questions? Reply to this email or write to <a class="accent" href="mailto:%1$s" style="color:%2$s;text-decoration:none">%1$s</a>."""
                .formatted(esc(supportEmail), ACCENT);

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
                        <tr><td class="muted" style="padding:8px 0 0;font-size:15px;line-height:1.55;color:%13$s">%4$s</td></tr>
                        <tr><td style="padding:20px 0 0">
                          <table role="presentation" cellpadding="0" cellspacing="0" border="0"><tr>
                            <td class="btn" style="background:%9$s;border-radius:10px">
                              <a href="%14$s" style="display:inline-block;padding:12px 20px;font-size:15px;font-weight:600;color:#ffffff;text-decoration:none">%15$s</a>
                            </td>
                          </tr></table>
                        </td></tr>
                        %16$s
                      </table>
                    </td></tr>
                    <tr><td class="muted" style="padding:20px 8px 0;font-size:12px;line-height:1.6;color:%13$s;text-align:center">
                      You get this email because of a change to your Trackr account.<br>
                      %17$s
                    </td></tr>
                  </table>
                </td></tr>
                </table>
                </body>
                </html>
                """.formatted(
                esc(subject), STYLE, BG, esc(paragraphs[0]), FONT,
                esc(appUrl), esc(appUrl + "/email/logo-mark.png"), esc(appUrl + "/email/logo-mark-light.png"), INK,
                SURFACE, BORDER, esc(username), MUTED, esc(buttonUrl), esc(buttonLabel), after, support);
    }
}
