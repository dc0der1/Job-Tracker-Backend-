package com.example.jobTracker.integrationTest;

import com.example.jobTracker.entities.Stage;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.repositories.IColumnRepository;
import com.example.jobTracker.repositories.IDocumentRepository;
import com.example.jobTracker.repositories.IFolderRepository;
import com.example.jobTracker.repositories.IJobRepository;
import com.example.jobTracker.repositories.IKanbanRepository;
import com.example.jobTracker.repositories.IUserRepository;
import com.example.jobTracker.services.InsightsService;
import com.example.jobTracker.services.JwtService;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Column stages, how far each job got, and the Insights endpoint. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InsightsTest {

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
        user = userRepository.save(new UserEntity("Insightful", "insights@example.com", "Password123@", new ArrayList<>()));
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

    private void premium() {
        UserEntity fresh = userRepository.findById(user.getId()).orElseThrow();
        fresh.setPremiumUntil(Instant.now().plus(Duration.ofDays(30)));
        userRepository.save(fresh);
    }

    private ResultActions perform(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.header("Authorization", "Bearer " + token));
    }

    private static String json(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString();
    }

    /** A new board's response body. */
    private String board(String title) throws Exception {
        return json(perform(post("/api/kanban/create").contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"" + title + "\"}")).andExpect(status().isCreated()));
    }

    private String column(String kanbanId, String name) throws Exception {
        return JsonPath.read(json(perform(post("/api/column/create").contentType(MediaType.APPLICATION_JSON)
                .content("{\"kanbanId\":\"" + kanbanId + "\",\"name\":\"" + name + "\"}"))), "$.columnId");
    }

    private String job(String columnId, String company, String extra) throws Exception {
        return JsonPath.read(json(perform(post("/api/job/create").contentType(MediaType.APPLICATION_JSON).content(
                "{\"columnId\":\"" + columnId + "\",\"company\":\"" + company + "\",\"position\":\"Developer\"" + extra + "}"))
                .andExpect(status().isCreated())), "$.jobId");
    }

    private void move(String jobId, String columnId) throws Exception {
        perform(patch("/api/job/" + jobId + "/move").contentType(MediaType.APPLICATION_JSON)
                .content("{\"columnId\":\"" + columnId + "\",\"index\":0}")).andExpect(status().isOk());
    }

    private ResultActions setStage(String columnId, String stage) throws Exception {
        return perform(patch("/api/column/" + columnId + "/stage").contentType(MediaType.APPLICATION_JSON)
                .content("{\"stage\":\"" + stage + "\"}"));
    }

    @Test
    void guess_readsEnglishAndSwedishNames() {
        assertThat(Stage.guess("Wishlist")).isEqualTo(Stage.SAVED);
        assertThat(Stage.guess("Applied")).isEqualTo(Stage.APPLIED);
        assertThat(Stage.guess("Followed up")).isEqualTo(Stage.APPLIED);
        assertThat(Stage.guess("Intervju")).isEqualTo(Stage.INTERVIEW);
        assertThat(Stage.guess("Offer 🎉")).isEqualTo(Stage.OFFER);
        assertThat(Stage.guess("Rejected after interview")).isEqualTo(Stage.REJECTED);
        assertThat(Stage.guess("Avslag")).isEqualTo(Stage.REJECTED);
    }

    @Test
    void columns_getAStage_fromTheirName() throws Exception {
        String body = board("Stages");
        List<String> stages = JsonPath.read(body, "$.columns[*].stage");
        assertThat(stages).containsExactly("APPLIED", "INTERVIEW", "APPLIED", "OFFER");

        perform(post("/api/column/create").contentType(MediaType.APPLICATION_JSON)
                .content("{\"kanbanId\":\"" + JsonPath.read(body, "$.kanbanId") + "\",\"name\":\"Rejected\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.stage").value("REJECTED"));
    }

    @Test
    void columns_getTheNextColour_andKeepAPickedOne_whenMoved() throws Exception {
        String body = board("Colours");
        String kanbanId = JsonPath.read(body, "$.kanbanId");
        List<String> colours = JsonPath.read(body, "$.columns[*].color");
        assertThat(colours).containsExactly("BLUE", "YELLOW", "GREEN", "PURPLE");

        String fifth = column(kanbanId, "Fifth");
        String first = JsonPath.read(body, "$.columns[0].columnId");
        perform(patch("/api/column/" + first + "/color").contentType(MediaType.APPLICATION_JSON).content("{\"color\":\"BLACK\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.color").value("BLACK"));
        perform(patch("/api/column/" + first + "/color").contentType(MediaType.APPLICATION_JSON).content("{\"color\":\"TEAL\"}"))
                .andExpect(status().isBadRequest());

        // Moving columns around doesn't change their colours.
        String moved = json(perform(patch("/api/column/" + first + "/position").contentType(MediaType.APPLICATION_JSON)
                .content("{\"position\":4}")).andExpect(status().isOk()));
        assertThat(JsonPath.<List<String>>read(moved, "$[?(@.columnId=='" + first + "')].color")).containsExactly("BLACK");
        assertThat(JsonPath.<List<String>>read(moved, "$[?(@.columnId=='" + fifth + "')].color")).containsExactly("ORANGE");
    }

    @Test
    void setStage_changesTheColumn_andRefusesBadInput() throws Exception {
        String body = board("Stages");
        String followedUp = JsonPath.read(body, "$.columns[2].columnId");

        setStage(followedUp, "INTERVIEW").andExpect(status().isOk()).andExpect(jsonPath("$.stage").value("INTERVIEW"));
        setStage(followedUp, "MAYBE").andExpect(status().isBadRequest());
        perform(patch("/api/column/" + followedUp + "/stage").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());

        // Someone else's column is "not found".
        UserEntity other = userRepository.save(new UserEntity("Someone", "other@example.com", "Password123@", new ArrayList<>()));
        mockMvc.perform(patch("/api/column/" + followedUp + "/stage").header("Authorization", "Bearer " + jwtService.generateToken(other))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"stage\":\"OFFER\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void insights_arePremiumOnly() throws Exception {
        perform(get("/api/insights"))
                .andExpect(status().is(402))
                .andExpect(jsonPath("$.premium").value(InsightsService.PREMIUM_ONLY));
    }

    @Test
    void insights_rememberHowFarAJobGot_afterItIsRejected() throws Exception {
        premium();
        String body = board("Graduate jobs");
        String kanbanId = JsonPath.read(body, "$.kanbanId");
        String applied = JsonPath.read(body, "$.columns[0].columnId");
        String interviewed = JsonPath.read(body, "$.columns[1].columnId");
        String rejected = column(kanbanId, "Rejected");

        String spotify = job(applied, "Spotify", ",\"appliedDate\":\"2026-11-02\",\"source\":\"https://www.linkedin.com/jobs/1\"");
        move(spotify, interviewed);
        move(spotify, rejected);
        String klarna = job(applied, "Klarna", ",\"workMode\":\"REMOTE\"");
        move(klarna, rejected);

        perform(get("/api/insights"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.boards", hasSize(1)))
                .andExpect(jsonPath("$.boards[0].title").value("Graduate jobs"))
                .andExpect(jsonPath("$.jobs", hasSize(2)));

        String insights = json(perform(get("/api/insights")));
        String s = "$.jobs[?(@.jobId=='" + spotify + "')]", k = "$.jobs[?(@.jobId=='" + klarna + "')]";
        assertThat(JsonPath.<List<String>>read(insights, s + ".boardId")).containsExactly(kanbanId);
        assertThat(JsonPath.<List<String>>read(insights, s + ".appliedDate")).containsExactly("2026-11-02");
        assertThat(JsonPath.<List<String>>read(insights, s + ".reached")).containsExactly("INTERVIEW");
        assertThat(JsonPath.<List<String>>read(insights, s + ".stage")).containsExactly("REJECTED");
        assertThat(JsonPath.<List<String>>read(insights, s + ".source")).containsExactly("https://www.linkedin.com/jobs/1");
        assertThat(JsonPath.<List<String>>read(insights, k + ".reached")).containsExactly("APPLIED");
        assertThat(JsonPath.<List<String>>read(insights, k + ".stage")).containsExactly("REJECTED");
        assertThat(JsonPath.<List<String>>read(insights, k + ".workMode")).containsExactly("REMOTE");
    }

    private List<String> reached(String jobId) throws Exception {
        return JsonPath.read(json(perform(get("/api/insights"))), "$.jobs[?(@.jobId=='" + jobId + "')].reached");
    }

    @Test
    void changingAStage_countsForTheJobsInTheColumn_butKeepsEarlierInterviews() throws Exception {
        premium();
        String body = board("Board");
        String applied = JsonPath.read(body, "$.columns[0].columnId");
        String interviewed = JsonPath.read(body, "$.columns[1].columnId");
        String followedUp = JsonPath.read(body, "$.columns[2].columnId");

        String waiting = job(followedUp, "Waiting AB", "");
        String talked = job(interviewed, "Talked AB", "");
        move(talked, followedUp);
        String reordered = job(applied, "Reordered AB", "");
        move(reordered, applied);

        // "Followed up" really means an interview here: both jobs in it count as one.
        setStage(followedUp, "INTERVIEW").andExpect(status().isOk());
        assertThat(reached(waiting)).containsExactly("INTERVIEW");
        assertThat(reached(talked)).containsExactly("INTERVIEW");

        // Undoing it: the job that was only ever in this column goes back to
        // APPLIED; the one that came from "Interviewed" keeps its interview.
        setStage(followedUp, "APPLIED").andExpect(status().isOk());
        assertThat(reached(waiting)).containsExactly("APPLIED");
        assertThat(reached(talked)).containsExactly("INTERVIEW");

        // Reordering inside a column changes nothing.
        assertThat(reached(reordered)).containsExactly("APPLIED");
    }
}
