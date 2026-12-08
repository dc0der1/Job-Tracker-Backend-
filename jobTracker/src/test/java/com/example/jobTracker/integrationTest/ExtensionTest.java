package com.example.jobTracker.integrationTest;

import com.example.jobTracker.entities.KanbanEntity;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.repositories.IColumnRepository;
import com.example.jobTracker.repositories.IDocumentRepository;
import com.example.jobTracker.repositories.IExtensionTokenRepository;
import com.example.jobTracker.repositories.IFolderRepository;
import com.example.jobTracker.repositories.IJobRepository;
import com.example.jobTracker.repositories.IKanbanRepository;
import com.example.jobTracker.repositories.IUserRepository;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;
import java.util.ArrayList;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The browser extension: connecting a browser, and adding the jobs it detects. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ExtensionTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private IUserRepository userRepository;
    @Autowired private IKanbanRepository kanbanRepository;
    @Autowired private IColumnRepository columnRepository;
    @Autowired private IJobRepository jobRepository;
    @Autowired private IFolderRepository folderRepository;
    @Autowired private IDocumentRepository documentRepository;
    @Autowired private IExtensionTokenRepository tokenRepository;
    @Autowired private JwtService jwtService;
    @Autowired private PasswordEncoder passwordEncoder;

    private UserEntity user;
    private String login;

    @BeforeEach
    void setUp() {
        cleanUp();
        user = userRepository.save(new UserEntity("Jo", "ext@example.com", passwordEncoder.encode("Password123@"), new ArrayList<>()));
        login = jwtService.generateToken(user);
    }

    @AfterEach
    void cleanUp() {
        tokenRepository.deleteAll();
        documentRepository.deleteAll();
        folderRepository.deleteAll();
        jobRepository.deleteAll();
        columnRepository.deleteAll();
        kanbanRepository.deleteAll();
        userRepository.deleteAll();
    }

    private ResultActions send(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request, String token, String body) throws Exception {
        request.header("Authorization", "Bearer " + token);
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(body);
        return mockMvc.perform(request);
    }

    private String connect() throws Exception {
        String body = send(post("/api/extension/connect"), login, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token", startsWith("trk_")))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.token");
    }

    private String board(String title) throws Exception {
        String body = send(post("/api/kanban/create"), login, "{\"title\":\"" + title + "\"}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.kanbanId");
    }

    private static String job(String kanbanId, String company, String position, String link) {
        return "{\"kanbanId\":\"" + kanbanId + "\",\"company\":\"" + company + "\",\"position\":\"" + position
                + "\",\"source\":" + (link == null ? "null" : "\"" + link + "\"")
                + ",\"location\":\"Stockholm\",\"appliedDate\":\"2026-12-08\"}";
    }

    @Test
    void connectedBrowser_seesItsBoards_andAddsJobsToTheAppliedColumn() throws Exception {
        String kanbanId = board("Summer hunt");
        String token = connect();

        send(get("/api/extension/me"), token, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("ext@example.com"))
                .andExpect(jsonPath("$.boards", hasSize(1)))
                .andExpect(jsonPath("$.boards[0].title").value("Summer hunt"))
                .andExpect(jsonPath("$.boards[0].columns", hasSize(4)));

        send(post("/api/extension/jobs"), token, job(kanbanId, "Spotify", "Backend Intern", "https://www.linkedin.com/jobs/view/123/"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.job.company").value("Spotify"))
                .andExpect(jsonPath("$.job.location").value("Stockholm"))
                .andExpect(jsonPath("$.boardTitle").value("Summer hunt"))
                .andExpect(jsonPath("$.columnName").value("Applied"));

        send(get("/api/kanban/" + kanbanId), login, null)
                .andExpect(jsonPath("$.columns[0].jobs[0].position").value("Backend Intern"))
                .andExpect(jsonPath("$.columns[0].count").value(1));
    }

    @Test
    void theSameJobTwice_isReported_unlessForced() throws Exception {
        String kanbanId = board("Hunt");
        String token = connect();
        send(post("/api/extension/jobs"), token, job(kanbanId, "Spotify", "Backend Intern", "https://www.linkedin.com/jobs/view/123/"))
                .andExpect(status().isCreated());

        // Same link, written differently.
        send(post("/api/extension/jobs"), token, job(kanbanId, "Spotify AB", "Intern", "http://linkedin.com/jobs/view/123"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.duplicate").value("“Backend Intern” at Spotify is already on this board, in Applied."));
        // Same company and position, no link.
        send(post("/api/extension/jobs"), token, job(kanbanId, " spotify ", "backend  intern", null))
                .andExpect(status().isConflict());

        String forced = job(kanbanId, "Spotify", "Backend Intern", null).replace("}", ",\"force\":true}");
        send(post("/api/extension/jobs"), token, forced).andExpect(status().isCreated());
        assertThat(jobRepository.count()).isEqualTo(2);
    }

    @Test
    void anotherColumn_canBeChosen_butOnlyOnTheSameBoard() throws Exception {
        String kanbanId = board("Hunt");
        String otherBoard = board("Other");
        String token = connect();
        String body = send(get("/api/kanban/" + kanbanId), login, null).andReturn().getResponse().getContentAsString();
        String interviewed = JsonPath.read(body, "$.columns[1].columnId");
        String otherColumn = JsonPath.read(send(get("/api/kanban/" + otherBoard), login, null)
                .andReturn().getResponse().getContentAsString(), "$.columns[0].columnId");

        send(post("/api/extension/jobs"), token, job(kanbanId, "Volvo", "UX Intern", null).replace("}", ",\"columnId\":\"" + interviewed + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.columnName").value("Interviewed"));
        send(post("/api/extension/jobs"), token, job(kanbanId, "IKEA", "Trainee", null).replace("}", ",\"columnId\":\"" + otherColumn + "\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void extensionToken_onlyWorksForTheExtensionsOwnRequests() throws Exception {
        String kanbanId = board("Hunt");
        String token = connect();

        send(get("/api/kanban/" + kanbanId), token, null).andExpect(status().isUnauthorized());
        send(get("/api/account"), token, null).andExpect(status().isUnauthorized());
        // It can't make more tokens or disconnect the other browsers.
        send(post("/api/extension/connect"), token, null).andExpect(status().isUnauthorized());
        send(post("/api/extension/disconnect-all"), token, null).andExpect(status().isUnauthorized());
        // A made-up token is refused.
        send(get("/api/extension/me"), "trk_madeup", null).andExpect(status().isUnauthorized());
    }

    @Test
    void someoneElsesBoard_isNotFound() throws Exception {
        UserEntity other = userRepository.save(new UserEntity("Other", "ext-other@example.com", "x", new ArrayList<>()));
        String theirBoard = JsonPath.read(send(post("/api/kanban/create"), jwtService.generateToken(other), "{\"title\":\"Theirs\"}")
                .andReturn().getResponse().getContentAsString(), "$.kanbanId");

        send(post("/api/extension/jobs"), connect(), job(theirBoard, "A", "B", null)).andExpect(status().isNotFound());
        assertThat(jobRepository.count()).isZero();
    }

    @Test
    void lockedBoards_areLeftOut_andRefused() throws Exception {
        String kanbanId = board("Hunt");
        KanbanEntity board = kanbanRepository.findById(UUID.fromString(kanbanId)).orElseThrow();
        board.setLocked(true);
        kanbanRepository.save(board);
        String token = connect();

        send(get("/api/extension/me"), token, null).andExpect(jsonPath("$.boards", hasSize(0)));
        send(post("/api/extension/jobs"), token, job(kanbanId, "A", "B", null)).andExpect(status().is4xxClientError());
        assertThat(jobRepository.count()).isZero();
    }

    @Test
    void disconnecting() throws Exception {
        String first = connect();
        String second = connect();
        send(get("/api/extension/status"), login, null).andExpect(jsonPath("$.connections").value(2));

        // The extension disconnects itself; the other browser keeps working.
        send(post("/api/extension/disconnect"), first, null).andExpect(status().isNoContent());
        send(get("/api/extension/me"), first, null).andExpect(status().isUnauthorized());
        send(get("/api/extension/me"), second, null).andExpect(status().isOk());

        // "Disconnect all" on the website.
        send(post("/api/extension/disconnect-all"), login, null).andExpect(status().isNoContent());
        send(get("/api/extension/me"), second, null).andExpect(status().isUnauthorized());
        assertThat(tokenRepository.count()).isZero();
    }

    @Test
    void changingThePassword_disconnectsEveryBrowser() throws Exception {
        String token = connect();
        UserEntity saved = userRepository.findById(user.getId()).orElseThrow();
        saved.setSessionsValidAfter(Instant.now().plusSeconds(1));
        userRepository.save(saved);

        send(get("/api/extension/me"), token, null).andExpect(status().isUnauthorized());
    }

    @Test
    void deletingTheAccount_removesItsConnections() throws Exception {
        connect();
        send(post("/api/account/delete"), login, "{\"email\":\"ext@example.com\"}").andExpect(status().isNoContent());
        assertThat(tokenRepository.count()).isZero();
        assertThat(userRepository.count()).isZero();
    }
}
