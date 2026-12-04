package com.example.jobTracker.integrationTest;

import com.example.jobTracker.entities.Plan;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.repositories.IColumnRepository;
import com.example.jobTracker.repositories.IDocumentRepository;
import com.example.jobTracker.repositories.IFolderRepository;
import com.example.jobTracker.repositories.IJobRepository;
import com.example.jobTracker.repositories.IKanbanRepository;
import com.example.jobTracker.repositories.IUserRepository;
import com.example.jobTracker.services.JwtService;
import com.example.jobTracker.services.KanbanService;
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
import java.util.ArrayList;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Free vs Premium: the board limit and /api/account. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PlanTest {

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
        user = userRepository.save(new UserEntity("Planner", "plan@example.com", "Password123@", new ArrayList<>()));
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

    private ResultActions createBoard(String title) throws Exception {
        return mockMvc.perform(post("/api/kanban/create")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"" + title + "\"}"));
    }

    private void premiumUntil(Instant until) {
        UserEntity fresh = userRepository.findById(user.getId()).orElseThrow();
        fresh.setPremiumUntil(until);
        userRepository.save(fresh);
    }

    @Test
    void freeAccounts_haveALimitedNumberOfBoards() throws Exception {
        for (int i = 0; i < Plan.FREE.getMaxBoards(); i++) createBoard("Board " + i).andExpect(status().isCreated());

        createBoard("One more")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value(KanbanService.boardLimitReached(Plan.FREE)));

        // Deleting one makes room again.
        kanbanRepository.delete(kanbanRepository.findAllByUserId(user.getId()).getFirst());
        createBoard("Replacement").andExpect(status().isCreated());
    }

    @Test
    void premiumAccounts_canHaveMoreBoards() throws Exception {
        premiumUntil(Instant.now().plus(Duration.ofDays(30)));
        for (int i = 0; i <= Plan.FREE.getMaxBoards(); i++) createBoard("Board " + i).andExpect(status().isCreated());
    }

    @Test
    void account_showsThePlanItsLimitsAndUsage() throws Exception {
        createBoard("Jobs").andExpect(status().isCreated());

        mockMvc.perform(get("/api/account").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("Planner"))
                .andExpect(jsonPath("$.plan").value("FREE"))
                .andExpect(jsonPath("$.premiumUntil").value(nullValue()))
                .andExpect(jsonPath("$.boards").value(1))
                .andExpect(jsonPath("$.maxBoards").value(Plan.FREE.getMaxBoards()))
                .andExpect(jsonPath("$.files").value(0))
                .andExpect(jsonPath("$.maxFiles").value(Plan.FREE.getMaxFiles()))
                .andExpect(jsonPath("$.storage").value(0))
                .andExpect(jsonPath("$.maxStorage").value(Plan.FREE.getMaxStorage()));

        premiumUntil(Instant.parse("2099-01-01T00:00:00Z"));
        mockMvc.perform(get("/api/account").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.plan").value("PREMIUM"))
                .andExpect(jsonPath("$.premiumUntil").value("2099-01-01T00:00:00Z"))
                .andExpect(jsonPath("$.maxBoards").value(Plan.PREMIUM.getMaxBoards()))
                .andExpect(jsonPath("$.maxStorage").value(Plan.PREMIUM.getMaxStorage()));
    }

    @Test
    void account_needsALogin() throws Exception {
        mockMvc.perform(get("/api/account")).andExpect(status().isForbidden());
    }
}
