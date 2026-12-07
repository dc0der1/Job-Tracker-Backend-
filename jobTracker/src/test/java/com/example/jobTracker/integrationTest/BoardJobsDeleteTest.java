package com.example.jobTracker.integrationTest;

import com.example.jobTracker.entities.KanbanEntity;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.repositories.IColumnRepository;
import com.example.jobTracker.repositories.IDocumentRepository;
import com.example.jobTracker.repositories.IFolderRepository;
import com.example.jobTracker.repositories.IJobRepository;
import com.example.jobTracker.repositories.IKanbanRepository;
import com.example.jobTracker.repositories.IUserRepository;
import com.example.jobTracker.services.JwtService;
import com.example.jobTracker.services.KanbanService;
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

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Deleting several jobs on a board at once, and "Clear columns". */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BoardJobsDeleteTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private IUserRepository userRepository;
    @Autowired private IKanbanRepository kanbanRepository;
    @Autowired private IColumnRepository columnRepository;
    @Autowired private IJobRepository jobRepository;
    @Autowired private IFolderRepository folderRepository;
    @Autowired private IDocumentRepository documentRepository;
    @Autowired private JwtService jwtService;

    private String token;
    private String otherToken;

    @BeforeEach
    void setUp() {
        cleanUp();
        UserEntity user = userRepository.save(new UserEntity("Jo", "jobs-bulk@example.com", "Password123@", new ArrayList<>()));
        UserEntity other = userRepository.save(new UserEntity("Other", "jobs-other@example.com", "Password123@", new ArrayList<>()));
        token = jwtService.generateToken(user);
        otherToken = jwtService.generateToken(other);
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

    private ResultActions post_(String path, String withToken, String body) throws Exception {
        return mockMvc.perform(post(path).header("Authorization", "Bearer " + withToken)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static String ids(List<String> ids) {
        return ids.stream().map(id -> "\"" + id + "\"").collect(Collectors.joining(",", "{\"ids\":[", "]}"));
    }

    /** A board's id and its first two columns' ids. */
    private record Board(String id, String first, String second) {}

    private Board board(String withToken) throws Exception {
        String body = post_("/api/kanban/create", withToken, "{\"title\":\"Hunt\"}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return new Board(JsonPath.read(body, "$.kanbanId"),
                JsonPath.read(body, "$.columns[0].columnId"), JsonPath.read(body, "$.columns[1].columnId"));
    }

    private String job(String columnId, String company, String withToken) throws Exception {
        String body = post_("/api/job/create", withToken,
                "{\"columnId\":\"" + columnId + "\",\"company\":\"" + company + "\",\"position\":\"Intern\"}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.jobId");
    }

    @Test
    void deletesTheChosenJobs_acrossColumns_andRenumbersTheRest() throws Exception {
        Board b = board(token);
        String a = job(b.first(), "A", token), keep = job(b.first(), "B", token), c = job(b.first(), "C", token);
        String d = job(b.second(), "D", token), keep2 = job(b.second(), "E", token);

        post_("/api/kanban/" + b.id() + "/jobs/delete", token, ids(List.of(a, c, d)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.columns[0].jobs[*].company").value(contains("B")))
                .andExpect(jsonPath("$.columns[0].count").value(1))
                .andExpect(jsonPath("$.columns[1].jobs[*].company").value(contains("E")));

        assertThat(jobRepository.findAll()).extracting(j -> j.getId().toString()).containsExactlyInAnyOrder(keep, keep2);
        assertThat(jobRepository.findById(UUID.fromString(keep)).orElseThrow().getSortOrder()).isZero();
    }

    @Test
    void allOrNothing_whenAJobIsOnAnotherBoard() throws Exception {
        Board mine = board(token);
        Board second = board(token);
        String here = job(mine.first(), "Here", token);
        String elsewhere = job(second.first(), "Elsewhere", token);

        post_("/api/kanban/" + mine.id() + "/jobs/delete", token, ids(List.of(here, elsewhere)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.*").value(contains(KanbanService.SOME_JOBS_NOT_FOUND)));
        assertThat(jobRepository.count()).isEqualTo(2);
    }

    @Test
    void cantDeleteFromSomeoneElsesBoard() throws Exception {
        Board theirs = board(otherToken);
        String job = job(theirs.first(), "Theirs", otherToken);

        post_("/api/kanban/" + theirs.id() + "/jobs/delete", token, ids(List.of(job))).andExpect(status().isNotFound());
        post_("/api/kanban/" + theirs.id() + "/jobs/clear", token, "").andExpect(status().isNotFound());
        assertThat(jobRepository.count()).isEqualTo(1);
    }

    @Test
    void needsAtLeastOneJob() throws Exception {
        Board b = board(token);
        post_("/api/kanban/" + b.id() + "/jobs/delete", token, "{\"ids\":[]}").andExpect(status().isBadRequest());
    }

    @Test
    void clear_emptiesEveryColumn_ofThisBoardOnly_andKeepsTheColumns() throws Exception {
        Board b = board(token);
        Board other = board(token);
        job(b.first(), "A", token);
        job(b.first(), "B", token);
        job(b.second(), "C", token);
        String kept = job(other.first(), "Other board", token);

        post_("/api/kanban/" + b.id() + "/jobs/clear", token, "")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.columns", hasSize(4)))
                .andExpect(jsonPath("$.columns[*].jobs[*]", empty()))
                .andExpect(jsonPath("$.columns[*].count", everyItem(org.hamcrest.Matchers.is(0))));

        assertThat(jobRepository.findAll()).extracting(j -> j.getId().toString()).containsExactly(kept);
        mockMvc.perform(get("/api/kanban/" + b.id()).header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.columns", hasSize(4)));
    }

    @Test
    void lockedBoards_cantBeChanged() throws Exception {
        Board b = board(token);
        String job = job(b.first(), "A", token);
        KanbanEntity locked = kanbanRepository.findById(UUID.fromString(b.id())).orElseThrow();
        locked.setLocked(true);
        kanbanRepository.save(locked);

        post_("/api/kanban/" + b.id() + "/jobs/delete", token, ids(List.of(job))).andExpect(status().is4xxClientError());
        post_("/api/kanban/" + b.id() + "/jobs/clear", token, "").andExpect(status().is4xxClientError());
        assertThat(jobRepository.count()).isEqualTo(1);
    }
}
