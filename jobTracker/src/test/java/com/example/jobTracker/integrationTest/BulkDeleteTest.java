package com.example.jobTracker.integrationTest;

import com.example.jobTracker.entities.DocumentEntity;
import com.example.jobTracker.entities.DocumentType;
import com.example.jobTracker.entities.FolderEntity;
import com.example.jobTracker.entities.Plan;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.repositories.IColumnRepository;
import com.example.jobTracker.repositories.IDocumentRepository;
import com.example.jobTracker.repositories.IFolderRepository;
import com.example.jobTracker.repositories.IJobRepository;
import com.example.jobTracker.repositories.IKanbanRepository;
import com.example.jobTracker.repositories.IUserRepository;
import com.example.jobTracker.services.DocumentService;
import com.example.jobTracker.services.JwtService;
import com.example.jobTracker.services.KanbanService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Deleting several boards, folders or files in one request. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(FakeFileStorage.Config.class)
class BulkDeleteTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private FakeFileStorage storage;
    @Autowired private IUserRepository userRepository;
    @Autowired private IKanbanRepository kanbanRepository;
    @Autowired private IColumnRepository columnRepository;
    @Autowired private IJobRepository jobRepository;
    @Autowired private IFolderRepository folderRepository;
    @Autowired private IDocumentRepository documentRepository;
    @Autowired private JwtService jwtService;

    private UserEntity user;
    private String token;
    private String otherToken;

    @BeforeEach
    void setUp() {
        cleanUp();
        user = userRepository.save(new UserEntity("Bulk", "bulk@example.com", "Password123@", new ArrayList<>()));
        UserEntity other = userRepository.save(new UserEntity("Other", "other-bulk@example.com", "Password123@", new ArrayList<>()));
        token = jwtService.generateToken(user);
        otherToken = jwtService.generateToken(other);
    }

    @AfterEach
    void cleanUp() {
        storage.objects.clear();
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

    private String createBoard(String title, String withToken) throws Exception {
        String body = post_("/api/kanban/create", withToken, "{\"title\":\"" + title + "\"}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.kanbanId");
    }

    private String createFolder(String name, String withToken) throws Exception {
        String body = post_("/api/folder/create", withToken, "{\"name\":\"" + name + "\"}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.folderId");
    }

    /** A saved file with bytes in storage. Returns its id. */
    private String file(String folderId) {
        String key = "documents/test/" + UUID.randomUUID();
        storage.objects.put(key, new byte[] {1});
        FolderEntity folder = folderRepository.findById(UUID.fromString(folderId)).orElseThrow();
        return documentRepository.save(DocumentEntity.builder()
                .storageKey(key).fileName("CV.pdf").type(DocumentType.PDF).size(1).folder(folder)
                .build()).getId().toString();
    }

    @Test
    void boards_deletesTheChosenOnes_withTheirColumns() throws Exception {
        String a = createBoard("Board A", token), b = createBoard("Board B", token), c = createBoard("Board C", token);

        post_("/api/kanban/delete", token, ids(List.of(a, b))).andExpect(status().isNoContent());

        mockMvc.perform(get("/api/kanban").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].kanbanId").value(c));
        assertThat(columnRepository.count()).isEqualTo(KanbanService.DEFAULT_COLUMNS.size());
    }

    @Test
    void boards_allOrNothing_whenOneIsntTheUsers() throws Exception {
        String mine = createBoard("Mine board", token);
        String theirs = createBoard("Their board", otherToken);

        post_("/api/kanban/delete", token, ids(List.of(mine, theirs)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$['Not found']").value(KanbanService.SOME_BOARDS_NOT_FOUND));
        assertThat(kanbanRepository.count()).isEqualTo(2);
    }

    @Test
    void boards_lockedOnesCanBeDeletedTogether() throws Exception {
        UserEntity fresh = userRepository.findById(user.getId()).orElseThrow();
        fresh.setPremiumUntil(Instant.now().plus(Duration.ofDays(1)));
        userRepository.save(fresh);
        List<String> boards = new ArrayList<>();
        for (int i = 0; i < Plan.FREE.getMaxBoards() + 2; i++) boards.add(createBoard("Board " + i, token));
        fresh = userRepository.findById(user.getId()).orElseThrow();
        fresh.setPremiumUntil(Instant.now().minus(Duration.ofMinutes(1)));
        userRepository.save(fresh);

        post_("/api/kanban/delete", token, ids(boards)).andExpect(status().isNoContent());
        assertThat(kanbanRepository.count()).isZero();
    }

    @Test
    void emptyOrMissingList_isRefused() throws Exception {
        post_("/api/kanban/delete", token, "{\"ids\":[]}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.ids").value("Choose at least one item to delete."));
        post_("/api/folder/delete", token, "{}").andExpect(status().isBadRequest());
    }

    @Test
    void folders_deletesThemWithTheirFiles_alsoFromStorage() throws Exception {
        String a = createFolder("Folder A", token), b = createFolder("Folder B", token), keep = createFolder("Keep", token);
        file(a); file(a); file(b);
        String kept = file(keep);

        post_("/api/folder/delete", token, ids(List.of(a, b))).andExpect(status().isNoContent());

        assertThat(folderRepository.count()).isEqualTo(1);
        assertThat(documentRepository.findAll()).extracting(d -> d.getId().toString()).containsExactly(kept);
        assertThat(storage.objects).hasSize(1);
    }

    @Test
    void folders_allOrNothing_whenOneIsntTheUsers() throws Exception {
        String mine = createFolder("Mine", token);
        String theirs = createFolder("Theirs", otherToken);
        file(mine);

        post_("/api/folder/delete", token, ids(List.of(mine, theirs)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$['Not found']").value(DocumentService.SOME_FOLDERS_NOT_FOUND));
        assertThat(folderRepository.count()).isEqualTo(2);
        assertThat(storage.objects).hasSize(1);
    }

    @Test
    void files_deletesTheChosenOnes_alsoFromStorage() throws Exception {
        String folder = createFolder("Folder", token);
        String a = file(folder), b = file(folder), c = file(folder);

        post_("/api/document/delete", token, ids(List.of(a, b))).andExpect(status().isNoContent());

        assertThat(documentRepository.findAll()).extracting(d -> d.getId().toString()).containsExactly(c);
        assertThat(storage.objects).hasSize(1);
    }

    @Test
    void files_allOrNothing_whenOneIsntTheUsers() throws Exception {
        String mine = file(createFolder("Mine", token));
        String theirs = file(createFolder("Theirs", otherToken));

        post_("/api/document/delete", otherToken, ids(List.of(mine, theirs)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$['Not found']").value(DocumentService.SOME_FILES_NOT_FOUND));
        assertThat(documentRepository.count()).isEqualTo(2);
    }
}
