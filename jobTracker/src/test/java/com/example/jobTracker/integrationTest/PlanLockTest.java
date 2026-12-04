package com.example.jobTracker.integrationTest;

import com.example.jobTracker.entities.DocumentEntity;
import com.example.jobTracker.entities.DocumentType;
import com.example.jobTracker.entities.FolderEntity;
import com.example.jobTracker.entities.KanbanEntity;
import com.example.jobTracker.entities.Plan;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.exceptions.LockedException;
import com.example.jobTracker.repositories.IColumnRepository;
import com.example.jobTracker.repositories.IDocumentRepository;
import com.example.jobTracker.repositories.IFolderRepository;
import com.example.jobTracker.repositories.IJobRepository;
import com.example.jobTracker.repositories.IKanbanRepository;
import com.example.jobTracker.repositories.IUserRepository;
import com.example.jobTracker.services.JwtService;
import com.example.jobTracker.services.KanbanService;
import com.example.jobTracker.services.PlanLockService;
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

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** What happens to boards, folders and files beyond the free plan when Premium ends. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(FakeFileStorage.Config.class)
class PlanLockTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private IUserRepository userRepository;
    @Autowired private IKanbanRepository kanbanRepository;
    @Autowired private IColumnRepository columnRepository;
    @Autowired private IJobRepository jobRepository;
    @Autowired private IFolderRepository folderRepository;
    @Autowired private IDocumentRepository documentRepository;
    @Autowired private JwtService jwtService;

    private static final Instant START = Instant.parse("2026-01-01T00:00:00Z");

    private UserEntity user;
    private String token;
    /** Oldest first. */
    private final List<UUID> boards = new ArrayList<>();
    private final List<UUID> folders = new ArrayList<>();

    @BeforeEach
    void setUp() {
        cleanUp();
        boards.clear();
        folders.clear();
        user = new UserEntity("Former premium", "former@example.com", "Password123@", new ArrayList<>());
        user.setPremiumUntil(Instant.now().minus(Duration.ofDays(1)));
        user = userRepository.save(user);
        token = jwtService.generateToken(user);
        // Two more boards and one more folder than the free plan allows.
        for (int i = 0; i < Plan.FREE.getMaxBoards() + 2; i++) boards.add(board("Board " + i, i));
        for (int i = 0; i < Plan.FREE.getMaxFolders() + 1; i++) folders.add(folder("Folder " + i, i));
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

    private UUID board(String title, int minutes) {
        return kanbanRepository.save(KanbanEntity.builder()
                .kanbanTitle(title)
                .user(user)
                .createdAt(START.plus(Duration.ofMinutes(minutes)))
                .build()).getId();
    }

    private UUID folder(String name, int minutes) {
        return folderRepository.save(FolderEntity.builder()
                .name(name)
                .user(user)
                .createdAt(START.plus(Duration.ofMinutes(minutes)))
                .build()).getId();
    }

    private UUID file(UUID folderId, long size, int minutes) {
        return documentRepository.save(DocumentEntity.builder()
                .storageKey("documents/test/" + UUID.randomUUID())
                .fileName("CV " + minutes + ".pdf")
                .type(DocumentType.PDF)
                .size(size)
                .uploadedAt(START.plus(Duration.ofMinutes(minutes)))
                .folder(folderRepository.findById(folderId).orElseThrow())
                .build()).getId();
    }

    private UUID lastFolder() {
        return folders.getLast();
    }

    private ResultActions perform(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.header("Authorization", "Bearer " + token));
    }

    private ResultActions account() throws Exception {
        return perform(get("/api/account"));
    }

    private ResultActions choose(List<UUID> boardIds, List<UUID> folderIds, List<UUID> documentIds) throws Exception {
        return perform(post("/api/account/free-plan/choose")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"boardIds\":" + ids(boardIds) + ",\"folderIds\":" + ids(folderIds)
                        + ",\"documentIds\":" + ids(documentIds) + "}"));
    }

    private static String ids(List<UUID> ids) {
        return ids.stream().map(id -> "\"" + id + "\"").collect(Collectors.joining(",", "[", "]"));
    }

    private void premiumUntil(Instant until) {
        UserEntity fresh = userRepository.findById(user.getId()).orElseThrow();
        fresh.setPremiumUntil(until);
        userRepository.save(fresh);
    }

    @Test
    void whenPremiumEnds_theOldestItemsStayUsable_andTheRestIsLocked() throws Exception {
        for (int i = 0; i <= Plan.FREE.getMaxFiles(); i++) file(folders.getFirst(), 10, i);
        file(lastFolder(), 10, 100);

        account().andExpect(status().isOk())
                .andExpect(jsonPath("$.plan").value("FREE"))
                .andExpect(jsonPath("$.premiumEndedAt").value(notNullValue()))
                .andExpect(jsonPath("$.boards").value(Plan.FREE.getMaxBoards()))
                .andExpect(jsonPath("$.lockedBoards").value(2))
                .andExpect(jsonPath("$.folders").value(Plan.FREE.getMaxFolders()))
                .andExpect(jsonPath("$.lockedFolders").value(1))
                .andExpect(jsonPath("$.files").value(Plan.FREE.getMaxFiles()))
                // The newest file in the kept folder, and the file in the locked folder.
                .andExpect(jsonPath("$.lockedFiles").value(2))
                .andExpect(jsonPath("$.canChoose").value(true));

        perform(get("/api/kanban/" + boards.get(0))).andExpect(status().isOk());
        perform(get("/api/kanban/" + boards.get(3)))
                .andExpect(status().is(423))
                .andExpect(jsonPath("$.locked").value(LockedException.BOARD));
        perform(get("/api/kanban"))
                .andExpect(jsonPath("$", hasSize(5)))
                .andExpect(jsonPath("$[?(@.locked == true)]", hasSize(2)));
        perform(get("/api/folder"))
                .andExpect(jsonPath("$[?(@.locked == true)]", hasSize(1)));
    }

    @Test
    void lockedBoards_canOnlyBeDeleted_andDontFreeASlot() throws Exception {
        UUID locked = boards.get(4);
        perform(put("/api/kanban/" + locked).contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"New board\"}"))
                .andExpect(status().is(423));
        perform(post("/api/column/create").contentType(MediaType.APPLICATION_JSON)
                .content("{\"kanbanId\":\"" + locked + "\",\"name\":\"Extra\"}"))
                .andExpect(status().is(423));

        perform(delete("/api/kanban/" + locked)).andExpect(status().isNoContent());
        // The locked board didn't count toward the limit, so deleting it frees nothing.
        perform(post("/api/kanban/create").contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"New board\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value(KanbanService.boardLimitReached(Plan.FREE)));

        // Deleting a usable board does; the other locked board stays locked.
        perform(delete("/api/kanban/" + boards.get(0))).andExpect(status().isNoContent());
        perform(post("/api/kanban/create").contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"New board\"}"))
                .andExpect(status().isCreated());
        perform(get("/api/kanban/" + boards.get(3))).andExpect(status().is(423));
    }

    @Test
    void lockedFoldersAndFiles_canOnlyBeDeleted() throws Exception {
        UUID usableFile = file(folders.getFirst(), 10, 0);
        UUID lockedFile = file(lastFolder(), 10, 1);
        account().andExpect(jsonPath("$.lockedFolders").value(1));

        perform(patch("/api/folder/" + lastFolder()).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"X\"}"))
                .andExpect(status().is(423))
                .andExpect(jsonPath("$.locked").value(LockedException.FOLDER));
        perform(post("/api/document/upload-url").contentType(MediaType.APPLICATION_JSON)
                .content("{\"folderId\":\"" + lastFolder() + "\",\"fileName\":\"CV.pdf\",\"size\":10}"))
                .andExpect(status().is(423));
        // The owner can always download a copy, even of a locked file.
        perform(get("/api/document/" + lockedFile + "/download-url")).andExpect(status().isOk());
        perform(patch("/api/document/" + lockedFile + "/folder").contentType(MediaType.APPLICATION_JSON)
                .content("{\"folderId\":\"" + folders.getFirst() + "\"}"))
                .andExpect(status().is(423))
                .andExpect(jsonPath("$.locked").value(LockedException.FILE));
        perform(patch("/api/document/" + usableFile + "/folder").contentType(MediaType.APPLICATION_JSON)
                .content("{\"folderId\":\"" + lastFolder() + "\"}"))
                .andExpect(status().is(423));
        perform(get("/api/document/" + usableFile + "/download-url")).andExpect(status().isOk());

        perform(delete("/api/document/" + lockedFile)).andExpect(status().isNoContent());
        perform(delete("/api/folder/" + lastFolder())).andExpect(status().isNoContent());
        account().andExpect(jsonPath("$.lockedFolders").value(0))
                .andExpect(jsonPath("$.canChoose").value(true));
    }

    @Test
    void choose_keepsExactlyTheChosenItems_once() throws Exception {
        UUID oldFile = file(folders.getFirst(), 10, 0);
        UUID keptFile = file(lastFolder(), 10, 1);

        choose(List.of(boards.get(3), boards.get(4)), List.of(lastFolder()), List.of(keptFile))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.boards").value(2))
                .andExpect(jsonPath("$.lockedBoards").value(3))
                .andExpect(jsonPath("$.folders").value(1))
                .andExpect(jsonPath("$.lockedFolders").value(Plan.FREE.getMaxFolders()))
                .andExpect(jsonPath("$.files").value(1))
                .andExpect(jsonPath("$.canChoose").value(false));

        perform(get("/api/kanban/" + boards.get(0))).andExpect(status().is(423));
        perform(get("/api/kanban/" + boards.get(4))).andExpect(status().isOk());
        perform(get("/api/document/" + keptFile + "/download-url")).andExpect(status().isOk());
        perform(patch("/api/document/" + oldFile + "/folder").contentType(MediaType.APPLICATION_JSON)
                .content("{\"folderId\":\"" + lastFolder() + "\"}"))
                .andExpect(status().is(423));

        // A board slot is still free.
        perform(post("/api/kanban/create").contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"New board\"}"))
                .andExpect(status().isCreated());

        choose(List.of(boards.get(0)), List.of(), List.of())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.choice").value(PlanLockService.ALREADY_CHOSEN));
        perform(post("/api/account/free-plan/keep-oldest"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.choice").value(PlanLockService.ALREADY_CHOSEN));
    }

    @Test
    void choose_refusesChoicesBeyondTheFreePlan() throws Exception {
        UUID small = file(folders.getFirst(), 10, 0);
        UUID big1 = file(folders.getFirst(), 30L * 1024 * 1024, 1);
        UUID big2 = file(folders.getFirst(), 30L * 1024 * 1024, 2);

        choose(boards.subList(0, 4), List.of(), List.of())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.choice").value("Choose up to " + Plan.FREE.getMaxBoards() + " boards."));
        choose(List.of(), folders, List.of())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.choice").value("Choose up to " + Plan.FREE.getMaxFolders() + " folders."));
        choose(List.of(), List.of(lastFolder()), List.of(small))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.choice").value(PlanLockService.FILE_OUTSIDE_FOLDER));
        choose(List.of(), List.of(folders.getFirst()), List.of(big1, big2))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.choice").value(
                        "The chosen files take more than 50 MB. Choose fewer or smaller files."));
        choose(List.of(UUID.randomUUID()), List.of(), List.of())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.choice").value(PlanLockService.NOT_FOUND));

        // None of that used up the choice.
        account().andExpect(jsonPath("$.canChoose").value(true));
    }

    @Test
    void keepOldest_usesUpTheChoice() throws Exception {
        perform(post("/api/account/free-plan/keep-oldest"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.boards").value(Plan.FREE.getMaxBoards()))
                .andExpect(jsonPath("$.lockedBoards").value(2))
                .andExpect(jsonPath("$.canChoose").value(false));
        perform(get("/api/kanban/" + boards.get(2))).andExpect(status().isOk());
    }

    @Test
    void premiumAgain_unlocksEverything_andANewDowngradeAllowsANewChoice() throws Exception {
        perform(post("/api/account/free-plan/keep-oldest")).andExpect(status().isOk());

        premiumUntil(Instant.now().plus(Duration.ofDays(30)));
        account().andExpect(jsonPath("$.plan").value("PREMIUM"))
                .andExpect(jsonPath("$.lockedBoards").value(0))
                .andExpect(jsonPath("$.lockedFolders").value(0))
                .andExpect(jsonPath("$.canChoose").value(false));
        perform(get("/api/kanban/" + boards.get(4))).andExpect(status().isOk());
        perform(post("/api/account/free-plan/keep-oldest"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.choice").value(PlanLockService.NOT_ON_FREE));

        premiumUntil(Instant.now().minus(Duration.ofMinutes(1)));
        account().andExpect(jsonPath("$.lockedBoards").value(2))
                .andExpect(jsonPath("$.canChoose").value(true));
    }

    @Test
    void newFreeAccounts_haveNothingToChoose() throws Exception {
        UserEntity fresh = userRepository.save(new UserEntity("New", "new@example.com", "Password123@", new ArrayList<>()));
        mockMvc.perform(get("/api/account").header("Authorization", "Bearer " + jwtService.generateToken(fresh)))
                .andExpect(jsonPath("$.lockedBoards").value(0))
                .andExpect(jsonPath("$.premiumEndedAt").doesNotExist())
                .andExpect(jsonPath("$.canChoose").value(false));
    }
}
