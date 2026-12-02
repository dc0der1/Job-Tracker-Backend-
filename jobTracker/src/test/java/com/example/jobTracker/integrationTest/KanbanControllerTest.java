package com.example.jobTracker.integrationTest;

import com.example.jobTracker.entities.KanbanEntity;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.repositories.IKanbanRepository;
import com.example.jobTracker.repositories.IUserRepository;
import com.example.jobTracker.services.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Integration test for KanbanController: full Spring context, real security filter chain
 * with JWT authentication, real KanbanService and an H2 database.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class KanbanControllerTest {

    private static final String URL = "/api/kanban/create";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private IKanbanRepository kanbanRepository;

    @Autowired
    private IUserRepository userRepository;

    @Autowired
    private JwtService jwtService;

    private UserEntity user;
    private String token;

    @BeforeEach
    void setUp() {
        // Kanbans reference users, so delete them first
        kanbanRepository.deleteAll();
        userRepository.deleteAll();

        user = userRepository.save(
                new UserEntity("Test", "test@gmail.com", "Password123@", new ArrayList<>())
        );
        token = jwtService.generateToken(user);
    }

    // ---------- Happy path ----------

    @Test
    void createKanban_withValidData_returns201AndSavesKanbanForUser() throws Exception {

        String body = """
                {
                    "title": "Job hunt 2026",
                    "description": "Tracking all my applications"
                }
                """;

        mockMvc.perform(post(URL)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", URL))
                .andExpect(jsonPath("$.kanbanId").exists())
                .andExpect(jsonPath("$.title").value("Job hunt 2026"))
                .andExpect(jsonPath("$.description").value("Tracking all my applications"));

        List<KanbanEntity> kanbans = kanbanRepository.findAll();
        assertEquals(1, kanbans.size());

        KanbanEntity saved = kanbans.getFirst();
        assertEquals("Job hunt 2026", saved.getKanbanTitle());
        assertEquals("Tracking all my applications", saved.getKanbanDescription());
        assertEquals(user.getId(), saved.getUser().getId());
    }

    @Test
    void createKanban_withoutDescription_returns201() throws Exception {

        String body = """
                {
                    "title": "Job hunt 2026"
                }
                """;

        mockMvc.perform(post(URL)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Job hunt 2026"))
                .andExpect(jsonPath("$.description").isEmpty());

        assertEquals(1, kanbanRepository.count());
    }

    @Test
    void createKanban_twiceForSameUser_savesBoth() throws Exception {

        for (String title : List.of("First board", "Second board")) {
            mockMvc.perform(post(URL)
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"title\": \"" + title + "\"}"))
                    .andExpect(status().isCreated());
        }

        assertEquals(2, kanbanRepository.count());
    }

    // ---------- Validation ----------

    @Test
    void createKanban_withTitleLessThan4Characters_returns400AndDoesNotSave() throws Exception {

        String body = """
                {
                    "title": "Job"
                }
                """;

        mockMvc.perform(post(URL)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title")
                        .value("Please make sure your kanban title is between 4-50 characters"));

        assertEquals(0, kanbanRepository.count());
    }

    @Test
    void createKanban_withTitleLongerThan50Characters_returns400AndDoesNotSave() throws Exception {

        String body = """
                {
                    "title": "%s"
                }
                """.formatted("a".repeat(51));

        mockMvc.perform(post(URL)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title")
                        .value("Please make sure your kanban title is between 4-50 characters"));

        assertEquals(0, kanbanRepository.count());
    }

    @Test
    void createKanban_withMissingTitle_returns400AndDoesNotSave() throws Exception {

        String body = """
                {
                    "description": "No title here"
                }
                """;

        mockMvc.perform(post(URL)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").exists());

        assertEquals(0, kanbanRepository.count());
    }

    // ---------- Security ----------

    @Test
    void createKanban_withoutToken_isRejectedAndDoesNotSave() throws Exception {

        String body = """
                {
                    "title": "Job hunt 2026"
                }
                """;

        mockMvc.perform(post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());

        assertEquals(0, kanbanRepository.count());
    }

    @Test
    void createKanban_withInvalidToken_returns401AndDoesNotSave() throws Exception {

        mockMvc.perform(post(URL)
                        .header("Authorization", "Bearer not-a-real-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\": \"Job hunt 2026\"}"))
                .andExpect(status().isUnauthorized());

        assertEquals(0, kanbanRepository.count());
    }
}
