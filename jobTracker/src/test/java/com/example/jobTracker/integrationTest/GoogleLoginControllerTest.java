package com.example.jobTracker.integrationTest;

import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.repositories.IColumnRepository;
import com.example.jobTracker.repositories.IDocumentContentRepository;
import com.example.jobTracker.repositories.IDocumentRepository;
import com.example.jobTracker.repositories.IFolderRepository;
import com.example.jobTracker.repositories.IJobRepository;
import com.example.jobTracker.repositories.IKanbanRepository;
import com.example.jobTracker.repositories.IUserRepository;
import com.example.jobTracker.services.GoogleAuthService;
import com.example.jobTracker.services.JwtService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * POST /api/user/google. Google's signature check is replaced by a mock decoder
 * (the real one is configured in GoogleIdTokenConfig); everything after it runs
 * for real: nonce check, account lookup/linking/creation and our JWT.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class GoogleLoginControllerTest {

    private static final String NONCE = "nonce-123";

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

    @MockitoBean
    private JwtDecoder googleIdTokenDecoder;

    @BeforeEach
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

    /** Makes the mock decoder accept "token" as an ID token with these claims. */
    private void googleSays(String token, Map<String, Object> claims) {
        Jwt.Builder jwt = Jwt.withTokenValue(token)
                .header("alg", "RS256")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(3600))
                .claim("nonce", NONCE);
        claims.forEach(jwt::claim);
        when(googleIdTokenDecoder.decode(token)).thenReturn(jwt.build());
    }

    private Map<String, Object> alex() {
        return Map.of("sub", "google-123", "email", "alex@gmail.com", "email_verified", true, "name", "Alex Andersson");
    }

    private org.springframework.test.web.servlet.ResultActions signIn(String token, String nonce) throws Exception {
        return mockMvc.perform(post("/api/user/google")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"idToken\":\"" + token + "\",\"nonce\":\"" + nonce + "\"}"));
    }

    @Test
    void firstSignIn_createsTheAccount_andReturnsOurJwt() throws Exception {
        googleSays("t1", alex());

        String body = signIn("t1", NONCE)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.newUser").value(true))
                .andReturn().getResponse().getContentAsString();

        UserEntity user = userRepository.findByGoogleSubject("google-123").orElseThrow();
        assertEquals("alex@gmail.com", user.getEmail());
        assertEquals("Alex Andersson", user.getUsername());
        assertNull(user.getPassword());
        // The token is ours, for this user, and works on protected endpoints.
        String token = JsonPath.read(body, "$.token");
        assertEquals(user.getId(), jwtService.validateToken(token));
        mockMvc.perform(get("/api/kanban").header("Authorization", "Bearer " + token)).andExpect(status().isOk());
    }

    @Test
    void laterSignIns_findTheSameAccount() throws Exception {
        googleSays("t1", alex());
        googleSays("t2", alex());
        String first = JsonPath.read(signIn("t1", NONCE).andReturn().getResponse().getContentAsString(), "$.userId");

        signIn("t2", NONCE)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.newUser").value(false))
                .andExpect(jsonPath("$.userId").value(first));
        assertEquals(1, userRepository.count());
    }

    @Test
    void existingPasswordAccountWithTheSameEmail_isLinked_andKeepsItsPassword() throws Exception {
        UserEntity existing = userRepository.save(new UserEntity(
                "Alex", "Alex@gmail.com", passwordEncoder.encode("Password123@"), new ArrayList<>()));
        googleSays("t1", alex());

        signIn("t1", NONCE)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.newUser").value(false))
                .andExpect(jsonPath("$.userId").value(existing.getId().toString()));

        UserEntity linked = userRepository.findById(existing.getId()).orElseThrow();
        assertEquals("google-123", linked.getGoogleSubject());
        mockMvc.perform(post("/api/user/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"Alex@gmail.com\",\"password\":\"Password123@\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void googleOnlyAccount_cantLogInWithAPassword() throws Exception {
        googleSays("t1", alex());
        signIn("t1", NONCE).andExpect(status().isOk());

        mockMvc.perform(post("/api/user/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"alex@gmail.com\",\"password\":\"Password123@\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$['Invalid login']").value("Invalid email or password"));
    }

    @Test
    void rejectsUnverifiedEmails() throws Exception {
        googleSays("t1", Map.of("sub", "google-9", "email", "x@example.com", "email_verified", false));

        signIn("t1", NONCE)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$['Invalid login']").value(GoogleAuthService.EMAIL_NOT_VERIFIED));
        assertEquals(0, userRepository.count());
    }

    @Test
    void rejectsInvalidTokensAndWrongNonces() throws Exception {
        when(googleIdTokenDecoder.decode("forged")).thenThrow(new BadJwtException("bad signature"));
        signIn("forged", NONCE)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$['Invalid login']").value(GoogleAuthService.INVALID_TOKEN));

        googleSays("t1", alex());
        signIn("t1", "another-nonce")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$['Invalid login']").value(GoogleAuthService.INVALID_TOKEN));

        mockMvc.perform(post("/api/user/google").contentType(MediaType.APPLICATION_JSON).content("{\"nonce\":\"n\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.idToken").value("ID token cannot be empty"));
        assertEquals(0, userRepository.count());
    }

    @Test
    void usernames_fitTheUsualLimits() throws Exception {
        googleSays("t1", Map.of("sub", "g-1", "email", "jo@gmail.com", "email_verified", true, "name", "Jo"));
        googleSays("t2", Map.of("sub", "g-2", "email", "maximilian@gmail.com", "email_verified", true,
                "name", "Maximilian Alexander von Something"));
        signIn("t1", NONCE).andExpect(status().isOk());
        signIn("t2", NONCE).andExpect(status().isOk());

        assertEquals("Trackr user", userRepository.findByGoogleSubject("g-1").orElseThrow().getUsername());
        assertEquals("Maximilian Alexander", userRepository.findByGoogleSubject("g-2").orElseThrow().getUsername());
    }
}
