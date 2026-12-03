package com.example.jobTracker.integrationTest;

import com.example.jobTracker.dtos.CreateKanbanRequest;
import com.example.jobTracker.entities.ColumnEntity;
import com.example.jobTracker.entities.KanbanEntity;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.repositories.IColumnRepository;
import com.example.jobTracker.repositories.IJobRepository;
import com.example.jobTracker.repositories.IKanbanRepository;
import com.example.jobTracker.repositories.IUserRepository;
import com.example.jobTracker.services.ColumnService;
import com.example.jobTracker.services.JwtService;
import com.example.jobTracker.services.KanbanService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.ArrayList;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** GET / PUT / DELETE /api/kanban/{id}: full Spring context, JWT security and H2. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class KanbanManagementControllerTest {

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
    private KanbanEntity kanban;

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

        kanban = kanbanService.createKanban(new CreateKanbanRequest("Job hunt 2026", "Summer internships"), user);
    }

    private UUID firstColumnId() {
        return columnRepository.findAll().stream()
                .filter(c -> c.getKanban().getId().equals(kanban.getId()) && c.getPosition() == 0)
                .map(ColumnEntity::getId)
                .findFirst()
                .orElseThrow();
    }

    // ---------- GET /api/kanban/{id} ----------

    @Test
    void getKanban_returnsTheBoardWithColumnsAndJobs() throws Exception {

        mockMvc.perform(post("/api/job/create")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"columnId\": \"%s\", \"company\": \"Spotify\", \"position\": \"Intern\" }"
                                .formatted(firstColumnId())))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/kanban/" + kanban.getId()).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kanbanId").value(kanban.getId().toString()))
                .andExpect(jsonPath("$.title").value("Job hunt 2026"))
                .andExpect(jsonPath("$.description").value("Summer internships"))
                .andExpect(jsonPath("$.columns.length()").value(4))
                .andExpect(jsonPath("$.columns[0].jobs[0].company").value("Spotify"));
    }

    @Test
    void getKanban_ownedBySomeoneElse_returns404() throws Exception {

        mockMvc.perform(get("/api/kanban/" + kanban.getId()).header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$['Not found']").value(ColumnService.KANBAN_NOT_FOUND));
    }

    @Test
    void getKanban_withInvalidId_returns400() throws Exception {

        mockMvc.perform(get("/api/kanban/not-a-uuid").header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());
    }

    // ---------- PUT /api/kanban/{id} ----------

    @Test
    void updateKanban_changesTitleAndDescription() throws Exception {

        mockMvc.perform(put("/api/kanban/" + kanban.getId())
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"title\": \"  Graduate programs \", \"description\": \"  \" }"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Graduate programs"))
                .andExpect(jsonPath("$.description").doesNotExist())
                .andExpect(jsonPath("$.columns.length()").value(4));

        KanbanEntity saved = kanbanRepository.findById(kanban.getId()).orElseThrow();
        assertEquals("Graduate programs", saved.getKanbanTitle());
        assertNull(saved.getKanbanDescription());
    }

    @Test
    void updateKanban_withInvalidData_returns400WithTheMessages() throws Exception {

        mockMvc.perform(put("/api/kanban/" + kanban.getId())
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"title\": \"Job\", \"description\": \"%s\" }".formatted("x".repeat(256))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Please make sure your kanban title is between 4-50 characters"))
                .andExpect(jsonPath("$.description").value("Please make sure your kanban description is at most 255 characters."));

        assertEquals("Job hunt 2026", kanbanRepository.findById(kanban.getId()).orElseThrow().getKanbanTitle());
    }

    @Test
    void updateKanban_ownedBySomeoneElse_returns404AndKeepsIt() throws Exception {

        mockMvc.perform(put("/api/kanban/" + kanban.getId())
                        .header("Authorization", "Bearer " + otherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"title\": \"Hacked board\" }"))
                .andExpect(status().isNotFound());

        assertEquals("Job hunt 2026", kanbanRepository.findById(kanban.getId()).orElseThrow().getKanbanTitle());
    }

    // ---------- DELETE /api/kanban/{id} ----------

    @Test
    void deleteKanban_returns204AndDeletesItsColumnsAndJobs() throws Exception {

        mockMvc.perform(post("/api/job/create")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"columnId\": \"%s\", \"company\": \"Spotify\", \"position\": \"Intern\" }"
                                .formatted(firstColumnId())))
                .andExpect(status().isCreated());

        mockMvc.perform(delete("/api/kanban/" + kanban.getId()).header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        assertFalse(kanbanRepository.existsById(kanban.getId()));
        assertEquals(0, columnRepository.count());
        assertEquals(0, jobRepository.count());
    }

    @Test
    void deleteKanban_ownedBySomeoneElse_returns404AndKeepsIt() throws Exception {

        mockMvc.perform(delete("/api/kanban/" + kanban.getId()).header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isNotFound());

        assertTrue(kanbanRepository.existsById(kanban.getId()));
        assertEquals(4, columnRepository.count());
    }
}
