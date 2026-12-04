package com.example.jobTracker.integrationTest;

import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.repositories.IColumnRepository;
import com.example.jobTracker.repositories.IDocumentRepository;
import com.example.jobTracker.repositories.IFolderRepository;
import com.example.jobTracker.repositories.IJobRepository;
import com.example.jobTracker.repositories.IKanbanRepository;
import com.example.jobTracker.repositories.IUserRepository;
import com.example.jobTracker.services.JwtService;
import com.example.jobTracker.services.ReportService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.util.ArrayList;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** The monthly report for Arbetsförmedlingen, and the job details it uses. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ReportTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private IUserRepository userRepository;
    @Autowired private IKanbanRepository kanbanRepository;
    @Autowired private IColumnRepository columnRepository;
    @Autowired private IJobRepository jobRepository;
    @Autowired private IFolderRepository folderRepository;
    @Autowired private IDocumentRepository documentRepository;
    @Autowired private JwtService jwtService;

    private UserEntity user;
    private String token;

    @BeforeEach
    void setUp() {
        cleanUp();
        user = userRepository.save(new UserEntity("Reporter", "report@example.com", "Password123@", new ArrayList<>()));
        token = jwtService.generateToken(user);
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

    private ResultActions perform(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.header("Authorization", "Bearer " + token));
    }

    /** A new board's first column id. */
    private String boardColumn(String title) throws Exception {
        String body = perform(post("/api/kanban/create").contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"" + title + "\"}")).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.columns[0].columnId");
    }

    private ResultActions job(String columnId, String company, String date, String extra) throws Exception {
        return perform(post("/api/job/create").contentType(MediaType.APPLICATION_JSON).content(
                "{\"columnId\":\"" + columnId + "\",\"company\":\"" + company + "\",\"position\":\"Developer\""
                        + (date == null ? "" : ",\"appliedDate\":\"" + date + "\"") + extra + "}"));
    }

    @Test
    void jobs_keepLocationAndWorkMode() throws Exception {
        String column = boardColumn("Board one");
        String body = job(column, "Spotify", "2026-10-03", ",\"location\":\" Stockholm \",\"workMode\":\"HYBRID\"")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.location").value("Stockholm"))
                .andExpect(jsonPath("$.workMode").value("HYBRID"))
                .andReturn().getResponse().getContentAsString();
        String jobId = JsonPath.read(body, "$.jobId");

        perform(put("/api/job/" + jobId).contentType(MediaType.APPLICATION_JSON)
                .content("{\"company\":\"Spotify\",\"position\":\"Developer\",\"location\":\"\",\"workMode\":null}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.location").doesNotExist())
                .andExpect(jsonPath("$.workMode").doesNotExist());

        job(column, "Klarna", null, ",\"workMode\":\"SOMETIMES\"").andExpect(status().isBadRequest());
        job(column, "Klarna", null, ",\"location\":\"" + "x".repeat(101) + "\"")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.location").value("Please make sure the location is at most 100 characters."));
    }

    @Test
    void report_isPremiumOnly() throws Exception {
        perform(get("/api/report").param("month", "2026-10"))
                .andExpect(status().is(402))
                .andExpect(jsonPath("$.premium").value(ReportService.PREMIUM_ONLY));
    }

    @Test
    void report_listsTheMonthsApplications_fromEveryBoard_oldestFirst() throws Exception {
        premium(true);
        String one = boardColumn("Summer jobs"), two = boardColumn("Graduate jobs");
        job(one, "Volvo", "2026-10-20", ",\"location\":\"Göteborg\",\"workMode\":\"ON_SITE\",\"source\":\"Platsbanken\"");
        job(two, "IKEA", "2026-10-02", ",\"workMode\":\"REMOTE\"");
        job(one, "Spotify", "2026-09-30", "");
        job(two, "Klarna", "2026-11-01", "");
        job(one, "No date AB", null, "");

        perform(get("/api/report").param("month", "2026-10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.month").value("2026-10"))
                .andExpect(jsonPath("$.deadline").value("2026-11-14"))
                .andExpect(jsonPath("$.applications", hasSize(2)))
                .andExpect(jsonPath("$.applications[0].company").value("IKEA"))
                .andExpect(jsonPath("$.applications[0].board").value("Graduate jobs"))
                .andExpect(jsonPath("$.applications[0].workMode").value("REMOTE"))
                .andExpect(jsonPath("$.applications[1].company").value("Volvo"))
                .andExpect(jsonPath("$.applications[1].appliedDate").value("2026-10-20"))
                .andExpect(jsonPath("$.applications[1].location").value("Göteborg"))
                .andExpect(jsonPath("$.applications[1].source").value("Platsbanken"))
                .andExpect(jsonPath("$.applications[1].position").value("Developer"));
    }

    @Test
    void report_defaultsToLastMonth_andRefusesABadMonth() throws Exception {
        premium(true);
        perform(get("/api/report"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.month").value(YearMonth.now().minusMonths(1).toString()));
        perform(get("/api/report").param("month", "October")).andExpect(status().isBadRequest());
    }

    @Test
    void report_onlyShowsTheUsersOwnJobs() throws Exception {
        premium(true);
        job(boardColumn("Mine board"), "Mine AB", "2026-10-05", "");
        UserEntity other = userRepository.save(new UserEntity("Other", "other-report@example.com", "Password123@", new ArrayList<>()));
        String otherToken = jwtService.generateToken(other);
        String body = mockMvc.perform(post("/api/kanban/create").header("Authorization", "Bearer " + otherToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Their board\"}")).andReturn().getResponse().getContentAsString();
        String column = JsonPath.read(body, "$.columns[0].columnId");
        mockMvc.perform(post("/api/job/create").header("Authorization", "Bearer " + otherToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"columnId\":\"" + column + "\",\"company\":\"Theirs AB\",\"position\":\"Developer\",\"appliedDate\":\"2026-10-06\"}"));

        perform(get("/api/report").param("month", "2026-10"))
                .andExpect(jsonPath("$.applications", hasSize(1)))
                .andExpect(jsonPath("$.applications[0].company").value("Mine AB"));
    }
}
