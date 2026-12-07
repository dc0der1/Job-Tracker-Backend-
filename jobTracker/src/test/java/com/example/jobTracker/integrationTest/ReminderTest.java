package com.example.jobTracker.integrationTest;

import com.example.jobTracker.email.Email;
import com.example.jobTracker.email.EmailException;
import com.example.jobTracker.email.EmailSender;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.repositories.IColumnRepository;
import com.example.jobTracker.repositories.IDocumentRepository;
import com.example.jobTracker.repositories.IFolderRepository;
import com.example.jobTracker.repositories.IJobRepository;
import com.example.jobTracker.repositories.IKanbanRepository;
import com.example.jobTracker.repositories.IUserRepository;
import com.example.jobTracker.services.JwtService;
import com.example.jobTracker.services.ReminderService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Follow-up and deadline reminder emails. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {"reminders.cron-secret=test-cron-secret", "app.url=https://trackr.test"})
class ReminderTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private IUserRepository userRepository;
    @Autowired private IKanbanRepository kanbanRepository;
    @Autowired private IColumnRepository columnRepository;
    @Autowired private IJobRepository jobRepository;
    @Autowired private IFolderRepository folderRepository;
    @Autowired private IDocumentRepository documentRepository;
    @Autowired private JwtService jwtService;
    @Autowired private ReminderService reminderService;
    @MockitoBean private EmailSender emailSender;

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 10);

    private UserEntity user;
    private String token;
    private String column;

    @BeforeEach
    void setUp() throws Exception {
        cleanUp();
        user = userRepository.save(new UserEntity("Remi", "remi@example.com", "Password123@", new ArrayList<>()));
        token = jwtService.generateToken(user);
        premium(true);
        column = boardColumn();
    }

    @AfterEach
    void cleanUp() {
        documentRepository.deleteAll();
        folderRepository.deleteAll();
        jobRepository.deleteAll();
        columnRepository.deleteAll();
        kanbanRepository.deleteAll();
        userRepository.deleteAll();
    }

    private void premium(boolean on) {
        UserEntity fresh = userRepository.findById(user.getId()).orElseThrow();
        fresh.setPremiumUntil(on ? Instant.now().plus(Duration.ofDays(30)) : null);
        userRepository.save(fresh);
    }

    private ResultActions perform(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.header("Authorization", "Bearer " + token));
    }

    private String boardColumn() throws Exception {
        String body = perform(post("/api/kanban/create").contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Job hunt\"}")).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.columns[0].columnId");
    }

    /** Creates a job; null dates are left out. Returns its id. */
    private String job(String company, LocalDate followUp, LocalDate deadline) throws Exception {
        String body = perform(post("/api/job/create").contentType(MediaType.APPLICATION_JSON).content(
                "{\"columnId\":\"" + column + "\",\"company\":\"" + company + "\",\"position\":\"Developer\""
                        + (followUp == null ? "" : ",\"followUpDate\":\"" + followUp + "\"")
                        + (deadline == null ? "" : ",\"deadline\":\"" + deadline + "\"") + "}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.jobId");
    }

    private List<Email> sentEmails() {
        ArgumentCaptor<Email> captor = ArgumentCaptor.forClass(Email.class);
        verify(emailSender, atLeast(0)).send(captor.capture());
        return captor.getAllValues();
    }

    @Test
    void noEmail_untilTheAccountHasConfirmedItsEmail() throws Exception {
        job("Spotify", TODAY, null);
        UserEntity fresh = userRepository.findById(user.getId()).orElseThrow();
        fresh.setEmailConfirmed(false);
        userRepository.save(fresh);

        assertThat(reminderService.sendDueReminders(TODAY)).isEqualTo(new ReminderService.RunResult(0, 0));
        assertThat(sentEmails()).isEmpty();

        fresh.setEmailConfirmed(true);
        userRepository.save(fresh);
        assertThat(reminderService.sendDueReminders(TODAY)).isEqualTo(new ReminderService.RunResult(1, 0));
    }

    @Test
    void jobs_keepTheirFollowUpDateAndDeadline() throws Exception {
        String id = job("Spotify", TODAY, TODAY.plusDays(5));
        perform(get("/api/kanban")).andExpect(status().isOk());
        perform(put("/api/job/" + id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"company\":\"Spotify\",\"position\":\"Developer\",\"followUpDate\":\"2026-12-20\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.followUpDate").value("2026-12-20"))
                .andExpect(jsonPath("$.deadline").doesNotExist());
    }

    @Test
    void oneEmail_listsDueFollowUpsAndDeadlines_andIsNotSentTwice() throws Exception {
        job("Spotify", TODAY, null);                       // follow up today
        job("Klarna", TODAY.minusDays(2), null);           // follow-up from 2 days ago, not reminded yet
        job("Volvo", null, TODAY.plusDays(1));             // closes tomorrow
        job("IKEA", TODAY.plusDays(1), TODAY.plusDays(4)); // neither is due yet
        job("King", TODAY.minusDays(4), TODAY.minusDays(1)); // too old / already closed

        assertThat(reminderService.sendDueReminders(TODAY)).isEqualTo(new ReminderService.RunResult(1, 0));
        List<Email> emails = sentEmails();
        assertThat(emails).hasSize(1);
        Email email = emails.getFirst();
        assertThat(email.to()).isEqualTo("remi@example.com");
        assertThat(email.subject()).isEqualTo("2 follow-ups due and 1 application closing soon");
        assertThat(email.text()).contains("Developer at Spotify (today)", "Developer at Klarna (since 8 Dec)",
                "Developer at Volvo (closes tomorrow)", "https://trackr.test/dashboard/");
        assertThat(email.text()).doesNotContain("IKEA", "King");
        assertThat(email.text()).contains("Questions? Reply to this email or write to support@jobtrackstar.com.");
        assertThat(email.html()).contains("mailto:support@jobtrackstar.com");
        assertThat(email.unsubscribeUrl()).startsWith("https://trackr.test/unsubscribe?token=");
        assertThat(email.oneClickUnsubscribeUrl()).startsWith("https://trackr.test/unsubscribe/one-click?token=");

        // A second run (e.g. a retry) sends nothing new.
        assertThat(reminderService.sendDueReminders(TODAY)).isEqualTo(new ReminderService.RunResult(0, 0));
        // The next day, IKEA's follow-up is due.
        reminderService.sendDueReminders(TODAY.plusDays(1));
        assertThat(sentEmails()).hasSize(2);
        assertThat(sentEmails().getLast().subject()).isEqualTo("Time to follow up with IKEA");
    }

    @Test
    void changingTheDate_makesANewReminderDue() throws Exception {
        String id = job("Spotify", TODAY, null);
        reminderService.sendDueReminders(TODAY);
        perform(put("/api/job/" + id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"company\":\"Spotify\",\"position\":\"Developer\",\"followUpDate\":\"" + TODAY.plusDays(1) + "\"}"))
                .andExpect(status().isOk());
        reminderService.sendDueReminders(TODAY.plusDays(1));
        assertThat(sentEmails()).hasSize(2);
    }

    @Test
    void onlyPremiumAccounts_withRemindersOn_getEmails() throws Exception {
        job("Spotify", TODAY, null);
        premium(false);
        reminderService.sendDueReminders(TODAY);
        assertThat(sentEmails()).isEmpty();

        premium(true);
        perform(patch("/api/account/reminders").contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reminderEmails").value(false));
        reminderService.sendDueReminders(TODAY);
        assertThat(sentEmails()).isEmpty();

        perform(patch("/api/account/reminders").contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":true}"))
                .andExpect(jsonPath("$.reminderEmails").value(true));
        perform(get("/api/account")).andExpect(jsonPath("$.reminderEmails").value(true));
        perform(patch("/api/account/reminders").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        reminderService.sendDueReminders(TODAY);
        assertThat(sentEmails()).hasSize(1);
    }

    @Test
    void aFailedEmail_isTriedAgainNextRun() throws Exception {
        job("Spotify", TODAY, null);
        doThrow(new EmailException("down")).when(emailSender).send(any());
        assertThat(reminderService.sendDueReminders(TODAY)).isEqualTo(new ReminderService.RunResult(0, 1));
        doNothing().when(emailSender).send(any());
        assertThat(reminderService.sendDueReminders(TODAY)).isEqualTo(new ReminderService.RunResult(1, 0));
    }

    @Test
    void userText_isEscapedInTheHtml() throws Exception {
        job("<b>Evil</b> & Co", TODAY, null);
        reminderService.sendDueReminders(TODAY);
        Email email = sentEmails().getFirst();
        assertThat(email.html()).contains("&lt;b&gt;Evil&lt;/b&gt; &amp; Co").doesNotContain("<b>Evil");
    }

    @Test
    void unsubscribeLink_turnsRemindersOff() throws Exception {
        job("Spotify", TODAY, null);
        reminderService.sendDueReminders(TODAY);
        String link = sentEmails().getFirst().unsubscribeUrl();
        String linkToken = link.substring(link.indexOf("token=") + 6);

        mockMvc.perform(post("/api/reminders/unsubscribe").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + linkToken + "\"}"))
                .andExpect(status().isOk());
        assertThat(userRepository.findById(user.getId()).orElseThrow().isReminderEmails()).isFalse();

        mockMvc.perform(post("/api/reminders/unsubscribe").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"not-a-real-token\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.token").value(ReminderService.UNKNOWN_LINK));
        mockMvc.perform(post("/api/reminders/unsubscribe").contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void dailyRun_needsTheCronSecret() throws Exception {
        job("Spotify", LocalDate.now(ReminderService.ZONE), null);
        mockMvc.perform(post("/api/internal/reminders/run")).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/internal/reminders/run").header("X-Cron-Secret", "wrong")).andExpect(status().isForbidden());
        // A user's login doesn't count either.
        perform(post("/api/internal/reminders/run")).andExpect(status().isForbidden());
        verify(emailSender, never()).send(any());

        mockMvc.perform(post("/api/internal/reminders/run").header("X-Cron-Secret", "test-cron-secret"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sent").value(1))
                .andExpect(jsonPath("$.failed").value(0));
    }
}
