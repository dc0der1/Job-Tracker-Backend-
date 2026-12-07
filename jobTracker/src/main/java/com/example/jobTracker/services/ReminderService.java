package com.example.jobTracker.services;

import com.example.jobTracker.email.Email;
import com.example.jobTracker.email.EmailException;
import com.example.jobTracker.email.EmailSender;
import com.example.jobTracker.email.ReminderEmail;
import com.example.jobTracker.entities.JobEntity;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.repositories.IJobRepository;
import com.example.jobTracker.repositories.IUserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Follow-up and deadline reminder emails (Premium). Run once a day by Cloud
 * Scheduler: each account with something due gets one email listing it all.
 */
@Slf4j
@Service
public class ReminderService {

    /** Days are counted in Swedish time. */
    public static final ZoneId ZONE = ZoneId.of("Europe/Stockholm");
    /** A missed run (or a retry) still sends follow-ups that came due this many days ago. */
    public static final int FOLLOW_UP_GRACE_DAYS = 3;
    /** Deadlines from today until this many days ahead are included. */
    public static final int DEADLINE_DAYS_AHEAD = 2;

    public static final String UNSUBSCRIBED = "Reminder emails are off. You can turn them on again on your Plan page.";
    public static final String UNKNOWN_LINK = "This unsubscribe link isn’t valid. You can turn reminder emails off on your Plan page.";

    private final IJobRepository jobRepository;
    private final IUserRepository userRepository;
    private final EmailSender emailSender;
    private final String appUrl;
    private final String supportEmail;
    private final SecureRandom random = new SecureRandom();

    public ReminderService(
            IJobRepository jobRepository,
            IUserRepository userRepository,
            EmailSender emailSender,
            @Value("${app.url:http://localhost:3000}") String appUrl,
            @Value("${email.support:}") String supportEmail
    ) {
        this.jobRepository = jobRepository;
        this.userRepository = userRepository;
        this.emailSender = emailSender;
        this.appUrl = appUrl.replaceAll("/+$", "");
        this.supportEmail = supportEmail;
    }

    /** How a run went: accounts emailed and emails that failed (those are retried next run). */
    public record RunResult(int sent, int failed) {}

    public RunResult sendDueReminders() {
        return sendDueReminders(LocalDate.now(Clock.system(ZONE)));
    }

    public RunResult sendDueReminders(LocalDate today) {
        List<JobEntity> due = jobRepository.findDueReminders(
                Instant.now(), today, today.minusDays(FOLLOW_UP_GRACE_DAYS), today.plusDays(DEADLINE_DAYS_AHEAD));

        Map<UUID, List<JobEntity>> byUser = new LinkedHashMap<>();
        for (JobEntity job : due) {
            byUser.computeIfAbsent(job.getColumn().getKanban().getUser().getId(), id -> new ArrayList<>()).add(job);
        }

        int sent = 0, failed = 0;
        for (List<JobEntity> jobs : byUser.values()) {
            UserEntity user = jobs.getFirst().getColumn().getKanban().getUser();
            List<JobEntity> followUps = jobs.stream().filter(j -> followUpDue(j, today)).toList();
            List<JobEntity> deadlines = jobs.stream().filter(j -> deadlineDue(j, today)).toList();
            try {
                String token = tokenFor(user);
                Email email = ReminderEmail.build(user.getEmail(), user.getUsername(), followUps, deadlines, today,
                        appUrl, appUrl + "/unsubscribe?token=" + token, appUrl + "/unsubscribe/one-click?token=" + token,
                        supportEmail);
                emailSender.send(email);
            } catch (EmailException e) {
                log.warn("Reminder email for user {} failed: {}", user.getId(), e.getMessage());
                failed++;
                continue;
            }
            // Only after sending, so a failed email is tried again on the next run.
            followUps.forEach(j -> jobRepository.markFollowUpReminded(j.getId(), j.getFollowUpDate()));
            deadlines.forEach(j -> jobRepository.markDeadlineReminded(j.getId(), j.getDeadline()));
            sent++;
        }
        log.info("Reminder run for {}: {} emails sent, {} failed", today, sent, failed);
        return new RunResult(sent, failed);
    }

    static boolean followUpDue(JobEntity job, LocalDate today) {
        LocalDate date = job.getFollowUpDate();
        return date != null && !date.isAfter(today) && !date.isBefore(today.minusDays(FOLLOW_UP_GRACE_DAYS))
                && !date.equals(job.getFollowUpRemindedFor());
    }

    static boolean deadlineDue(JobEntity job, LocalDate today) {
        LocalDate date = job.getDeadline();
        return date != null && !date.isBefore(today) && !date.isAfter(today.plusDays(DEADLINE_DAYS_AHEAD))
                && !date.equals(job.getDeadlineRemindedFor());
    }

    /** The user's unsubscribe token, created the first time it's needed. */
    private String tokenFor(UserEntity user) {
        if (user.getReminderToken() != null) return user.getReminderToken();
        byte[] bytes = new byte[24];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        if (userRepository.setReminderTokenIfMissing(user.getId(), token) == 1) return token;
        return userRepository.findById(user.getId()).orElseThrow().getReminderToken();
    }

    /** Turns reminder emails on or off for the account. */
    public void setReminderEmails(UserEntity user, boolean on) {
        userRepository.setReminderEmails(user.getId(), on);
        user.setReminderEmails(on);
    }

    /** From an email's unsubscribe link; false when the token is unknown. */
    public boolean unsubscribe(String token) {
        return token != null && !token.isBlank() && userRepository.unsubscribe(token) == 1;
    }
}
