package com.example.jobTracker.integrationTest;

import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.repositories.IColumnRepository;
import com.example.jobTracker.repositories.IDocumentContentRepository;
import com.example.jobTracker.repositories.IDocumentRepository;
import com.example.jobTracker.repositories.IFolderRepository;
import com.example.jobTracker.repositories.IJobRepository;
import com.example.jobTracker.repositories.IKanbanRepository;
import com.example.jobTracker.repositories.IUserRepository;
import com.example.jobTracker.services.JwtService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.ArrayList;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** CORS, security headers, SQL injection attempts and stale tokens. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class SecurityHardeningTest {

    private static final String FRONTEND = "http://localhost:3000";

    @Autowired private MockMvc mockMvc;
    @Autowired private IUserRepository userRepository;
    @Autowired private IKanbanRepository kanbanRepository;
    @Autowired private IColumnRepository columnRepository;
    @Autowired private IJobRepository jobRepository;
    @Autowired private IFolderRepository folderRepository;
    @Autowired private IDocumentRepository documentRepository;
    @Autowired private IDocumentContentRepository contentRepository;
    @Autowired private JwtService jwtService;
    @Autowired private PasswordEncoder passwordEncoder;

    private UserEntity user;
    private String token;

    @BeforeEach
    void setUp() {
        cleanUp();
        user = userRepository.save(new UserEntity(
                "Test", "test@gmail.com", passwordEncoder.encode("Password123@"), new ArrayList<>()));
        token = jwtService.generateToken(user);
    }

    @AfterEach
    void cleanUp() {
        contentRepository.deleteAll();
        documentRepository.deleteAll();
        folderRepository.deleteAll();
        jobRepository.deleteAll();
        columnRepository.deleteAll();
        kanbanRepository.deleteAll();
        userRepository.deleteAll();
    }

    // ---------- CORS ----------

    @Test
    void cors_allowsTheFrontendOrigin() throws Exception {
        mockMvc.perform(options("/api/kanban/create")
                        .header("Origin", FRONTEND)
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "Authorization, Content-Type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", FRONTEND))
                .andExpect(header().string("Access-Control-Allow-Methods", containsString("POST")))
                .andExpect(header().doesNotExist("Access-Control-Allow-Credentials"));

        mockMvc.perform(get("/api/kanban").header("Origin", FRONTEND).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", FRONTEND));
    }

    @Test
    void cors_rejectsOtherOrigins() throws Exception {
        mockMvc.perform(options("/api/kanban/create")
                        .header("Origin", "https://evil.example")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));

        // A simple cross-origin request with a stolen-looking token is refused outright.
        mockMvc.perform(get("/api/kanban").header("Origin", "https://evil.example").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }

    @Test
    void requestsWithoutAnOrigin_likeTheNextJsServer_stillWork() throws Exception {
        mockMvc.perform(get("/api/kanban").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    // ---------- Headers ----------

    @Test
    void responsesCarrySecurityHeaders() throws Exception {
        mockMvc.perform(get("/api/kanban").header("Authorization", "Bearer " + token))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'"))
                .andExpect(header().string("Referrer-Policy", "no-referrer"))
                .andExpect(header().string("Cache-Control", containsString("no-store")));
    }

    // ---------- SQL injection ----------

    @Test
    void sqlInjectionInLogin_isJustAWrongEmail() throws Exception {
        for (String email : new String[]{"' OR '1'='1", "test@gmail.com' --", "\" OR 1=1 --"}) {
            mockMvc.perform(post("/api/user/login").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"" + email.replace("\"", "\\\"") + "\",\"password\":\"x' OR '1'='1\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$['Invalid login']").value("Invalid email or password"));
        }
    }

    @Test
    void sqlInjectionInStoredText_isSavedAsPlainText() throws Exception {
        String payload = "x'); DROP TABLE users; --";
        mockMvc.perform(post("/api/folder/create").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + payload + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value(payload));

        mockMvc.perform(post("/api/kanban/create").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"' OR 1=1 --\",\"description\":\"\\\"; DELETE FROM kanbans; --\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("' OR 1=1 --"));

        assertEquals(1, userRepository.count());
        assertEquals(1, folderRepository.count());
        assertEquals(1, kanbanRepository.count());
    }

    @Test
    void sqlInjectionInPathIds_isABadRequest() throws Exception {
        mockMvc.perform(get("/api/kanban/1' OR '1'='1").header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$['Bad request']").value("Invalid kanbanId"));
    }

    // ---------- Tokens ----------

    @Test
    void tokenOfADeletedAccount_is401() throws Exception {
        userRepository.delete(user);
        mockMvc.perform(get("/api/kanban").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tamperedToken_is401() throws Exception {
        mockMvc.perform(get("/api/kanban").header("Authorization", "Bearer " + token + "x"))
                .andExpect(status().isUnauthorized());
    }
}
