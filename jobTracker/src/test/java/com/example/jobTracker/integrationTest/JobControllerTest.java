package com.example.jobTracker.integrationTest;

import com.example.jobTracker.dtos.CreateKanbanRequest;
import com.example.jobTracker.entities.ColumnEntity;
import com.example.jobTracker.entities.JobEntity;
import com.example.jobTracker.entities.KanbanEntity;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.repositories.IColumnRepository;
import com.example.jobTracker.repositories.IJobRepository;
import com.example.jobTracker.repositories.IKanbanRepository;
import com.example.jobTracker.repositories.IUserRepository;
import com.example.jobTracker.services.ColumnService;
import com.example.jobTracker.services.JobService;
import com.example.jobTracker.services.JwtService;
import com.example.jobTracker.services.KanbanService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Integration test for JobController: full Spring context, real security
 * filter chain with JWT authentication and an H2 database.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class JobControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private IJobRepository jobRepository;

    @Autowired
    private IColumnRepository columnRepository;

    @Autowired
    private IKanbanRepository kanbanRepository;

    @Autowired
    private IUserRepository userRepository;

    @Autowired
    private KanbanService kanbanService;

    @Autowired
    private JwtService jwtService;

    private String token;
    private String otherToken;
    private UUID applied;
    private UUID interviewed;

    @BeforeEach
    void setUp() {
        jobRepository.deleteAll();
        columnRepository.deleteAll();
        kanbanRepository.deleteAll();
        userRepository.deleteAll();

        UserEntity user = userRepository.save(
                new UserEntity("Test", "test@gmail.com", "Password123@", new ArrayList<>()));
        UserEntity other = userRepository.save(
                new UserEntity("Other", "other@gmail.com", "Password123@", new ArrayList<>()));
        token = jwtService.generateToken(user);
        otherToken = jwtService.generateToken(other);

        KanbanEntity kanban = kanbanService.createKanban(new CreateKanbanRequest("Job hunt 2026", null), user);
        List<ColumnEntity> columns = columnRepository.findAll().stream()
                .filter(c -> c.getKanban().getId().equals(kanban.getId()))
                .sorted(Comparator.comparingInt(ColumnEntity::getPosition))
                .toList();
        applied = columns.get(0).getId();
        interviewed = columns.get(1).getId();
    }

    private String createJob(UUID columnId, String company) throws Exception {
        String body = """
                { "columnId": "%s", "company": "%s", "position": "Intern" }
                """.formatted(columnId, company);
        String json = mockMvc.perform(post("/api/job/create")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(json, "$.jobId");
    }

    private int countOf(UUID columnId) {
        return columnRepository.findById(columnId).orElseThrow().getCount();
    }

    // ---------- POST /api/job/create ----------

    @Test
    void createJob_withAllFields_returns201AndTheJob() throws Exception {

        String body = """
                {
                  "columnId": "%s",
                  "company": "Spotify",
                  "position": "Backend Engineer Intern",
                  "appliedDate": "2026-11-12",
                  "description": "Platform team, Stockholm",
                  "contactName": "Sara Lind",
                  "contactRole": "Tech recruiter",
                  "contactType": "LINKEDIN",
                  "source": "https://www.lifeatspotify.com/jobs"
                }
                """.formatted(applied);

        mockMvc.perform(post("/api/job/create")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.jobId").exists())
                .andExpect(jsonPath("$.columnId").value(applied.toString()))
                .andExpect(jsonPath("$.company").value("Spotify"))
                .andExpect(jsonPath("$.position").value("Backend Engineer Intern"))
                .andExpect(jsonPath("$.appliedDate").value("2026-11-12"))
                .andExpect(jsonPath("$.contactName").value("Sara Lind"))
                .andExpect(jsonPath("$.contactRole").value("Tech recruiter"))
                .andExpect(jsonPath("$.contactType").value("LINKEDIN"))
                .andExpect(jsonPath("$.source").value("https://www.lifeatspotify.com/jobs"))
                .andExpect(jsonPath("$.sortOrder").value(0))
                .andExpect(jsonPath("$.column").doesNotExist());

        assertEquals(1, jobRepository.count());
        assertEquals(1, countOf(applied));
    }

    @Test
    void createJob_withMissingRequiredFields_returns400WithTheMessages() throws Exception {

        mockMvc.perform(post("/api/job/create")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"columnId\": \"%s\", \"company\": \" \", \"source\": \"%s\" }"
                                .formatted(applied, "x".repeat(501))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.company").value("Company cannot be blank"))
                .andExpect(jsonPath("$.position").value("Position cannot be blank"))
                .andExpect(jsonPath("$.source").value("Please make sure the source is at most 500 characters."));

        assertEquals(0, jobRepository.count());
    }

    @Test
    void createJob_withUnknownContactType_returns400() throws Exception {

        mockMvc.perform(post("/api/job/create")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"columnId\": \"%s\", \"company\": \"A\", \"position\": \"B\", \"contactType\": \"PIGEON\" }"
                                .formatted(applied)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$['Bad request']").value("Invalid request body"));
    }

    @Test
    void createJob_inSomeoneElsesColumn_returns404() throws Exception {

        mockMvc.perform(post("/api/job/create")
                        .header("Authorization", "Bearer " + otherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"columnId\": \"%s\", \"company\": \"A\", \"position\": \"B\" }".formatted(applied)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$['Not found']").value(ColumnService.COLUMN_NOT_FOUND));

        assertEquals(0, jobRepository.count());
    }

    @Test
    void createJob_withoutToken_isRejected() throws Exception {

        mockMvc.perform(post("/api/job/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"columnId\": \"%s\", \"company\": \"A\", \"position\": \"B\" }".formatted(applied)))
                .andExpect(status().isForbidden());
    }

    // ---------- GET /api/kanban includes jobs ----------

    @Test
    void getKanbans_returnsEachColumnsJobsInOrder() throws Exception {

        createJob(applied, "Spotify");
        createJob(applied, "Klarna");

        mockMvc.perform(get("/api/kanban").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].columns[0].count").value(2))
                .andExpect(jsonPath("$[0].columns[0].jobs.length()").value(2))
                .andExpect(jsonPath("$[0].columns[0].jobs[0].company").value("Spotify"))
                .andExpect(jsonPath("$[0].columns[0].jobs[1].company").value("Klarna"))
                .andExpect(jsonPath("$[0].columns[1].jobs.length()").value(0));
    }

    // ---------- PUT /api/job/{id} ----------

    @Test
    void updateJob_replacesTheDetails() throws Exception {

        String jobId = createJob(applied, "Spotify");

        mockMvc.perform(put("/api/job/" + jobId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"company\": \"Spotify\", \"position\": \"Data Engineer\", \"contactType\": \"EMAIL\" }"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.position").value("Data Engineer"))
                .andExpect(jsonPath("$.contactType").value("EMAIL"))
                .andExpect(jsonPath("$.columnId").value(applied.toString()));

        assertEquals("Data Engineer", jobRepository.findById(UUID.fromString(jobId)).orElseThrow().getPosition());
    }

    @Test
    void updateJob_ownedBySomeoneElse_returns404AndKeepsIt() throws Exception {

        String jobId = createJob(applied, "Spotify");

        mockMvc.perform(put("/api/job/" + jobId)
                        .header("Authorization", "Bearer " + otherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"company\": \"Hacked\", \"position\": \"Hacked\" }"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$['Not found']").value(JobService.JOB_NOT_FOUND));

        assertEquals("Spotify", jobRepository.findById(UUID.fromString(jobId)).orElseThrow().getCompany());
    }

    // ---------- PATCH /api/job/{id}/move ----------

    @Test
    void moveJob_toAnotherColumn_returnsBothColumnsAndUpdatesCounts() throws Exception {

        String spotify = createJob(applied, "Spotify");
        createJob(applied, "Klarna");
        createJob(interviewed, "Volvo");

        mockMvc.perform(patch("/api/job/" + spotify + "/move")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"columnId\": \"%s\", \"index\": 0 }".formatted(interviewed)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].columnId").value(applied.toString()))
                .andExpect(jsonPath("$[0].count").value(1))
                .andExpect(jsonPath("$[0].jobs[0].company").value("Klarna"))
                .andExpect(jsonPath("$[0].jobs[0].sortOrder").value(0))
                .andExpect(jsonPath("$[1].columnId").value(interviewed.toString()))
                .andExpect(jsonPath("$[1].count").value(2))
                .andExpect(jsonPath("$[1].jobs[0].company").value("Spotify"))
                .andExpect(jsonPath("$[1].jobs[1].company").value("Volvo"));

        // Persisted, and the job still exists (moving must not delete it).
        JobEntity moved = jobRepository.findById(UUID.fromString(spotify)).orElseThrow();
        assertEquals(interviewed, moved.getColumn().getId());
        assertEquals(3, jobRepository.count());
        assertEquals(1, countOf(applied));
        assertEquals(2, countOf(interviewed));
    }

    @Test
    void moveJob_withinTheSameColumn_reorders() throws Exception {

        String spotify = createJob(applied, "Spotify");
        createJob(applied, "Klarna");

        mockMvc.perform(patch("/api/job/" + spotify + "/move")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"columnId\": \"%s\", \"index\": 1 }".formatted(applied)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].jobs[0].company").value("Klarna"))
                .andExpect(jsonPath("$[0].jobs[1].company").value("Spotify"));
    }

    @Test
    void moveJob_withNegativeIndex_returns400() throws Exception {

        String spotify = createJob(applied, "Spotify");

        mockMvc.perform(patch("/api/job/" + spotify + "/move")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"columnId\": \"%s\", \"index\": -1 }".formatted(interviewed)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.index").value("Index cannot be negative"));
    }

    @Test
    void moveJob_ownedBySomeoneElse_returns404() throws Exception {

        String spotify = createJob(applied, "Spotify");

        mockMvc.perform(patch("/api/job/" + spotify + "/move")
                        .header("Authorization", "Bearer " + otherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"columnId\": \"%s\", \"index\": 0 }".formatted(interviewed)))
                .andExpect(status().isNotFound());

        assertEquals(applied, jobRepository.findById(UUID.fromString(spotify)).orElseThrow().getColumn().getId());
    }

    // ---------- DELETE ----------

    @Test
    void deleteJob_returns204AndUpdatesTheCount() throws Exception {

        String spotify = createJob(applied, "Spotify");
        createJob(applied, "Klarna");

        mockMvc.perform(delete("/api/job/" + spotify).header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        assertFalse(jobRepository.existsById(UUID.fromString(spotify)));
        assertEquals(1, countOf(applied));
    }

    @Test
    void deleteJob_ownedBySomeoneElse_returns404AndKeepsIt() throws Exception {

        String spotify = createJob(applied, "Spotify");

        mockMvc.perform(delete("/api/job/" + spotify).header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isNotFound());

        assertTrue(jobRepository.existsById(UUID.fromString(spotify)));
    }

    @Test
    void deleteColumn_alsoDeletesItsJobs() throws Exception {

        createJob(applied, "Spotify");
        createJob(interviewed, "Volvo");

        mockMvc.perform(delete("/api/column/" + applied).header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        assertEquals(1, jobRepository.count());
        assertTrue(columnRepository.existsById(interviewed));
    }
}
