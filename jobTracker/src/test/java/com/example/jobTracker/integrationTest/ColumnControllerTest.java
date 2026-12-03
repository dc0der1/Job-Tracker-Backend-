package com.example.jobTracker.integrationTest;

import com.example.jobTracker.dtos.CreateKanbanRequest;
import com.example.jobTracker.entities.ColumnEntity;
import com.example.jobTracker.entities.KanbanEntity;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.repositories.IColumnRepository;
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
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Integration test for ColumnController and GET /api/kanban: full Spring context,
 * real security filter chain with JWT authentication and an H2 database.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class ColumnControllerTest {

    @Autowired
    private MockMvc mockMvc;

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
        // Columns belong to kanbans, kanbans belong to users: delete in that order
        columnRepository.deleteAll();
        kanbanRepository.deleteAll();
        userRepository.deleteAll();

        UserEntity user = userRepository.save(
                new UserEntity("Test", "test@gmail.com", "Password123@", new ArrayList<>()));
        UserEntity other = userRepository.save(
                new UserEntity("Other", "other@gmail.com", "Password123@", new ArrayList<>()));
        token = jwtService.generateToken(user);
        otherToken = jwtService.generateToken(other);

        kanban = kanbanService.createKanban(new CreateKanbanRequest("Job hunt 2026", null), user);
    }

    // ---------- Default columns + GET /api/kanban ----------

    @Test
    void newKanban_startsWithTheFourDefaultColumnsInOrder() {

        List<String> names = columnRepository.findAll().stream()
                .sorted(Comparator.comparingInt(ColumnEntity::getPosition))
                .map(ColumnEntity::getColumnName)
                .toList();

        assertEquals(List.of("Applied", "Interviewed", "Followed up", "Offer"), names);
    }

    @Test
    void getKanbans_returnsOnlyTheUsersBoardsWithOrderedColumns() throws Exception {

        mockMvc.perform(get("/api/kanban").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].kanbanId").value(kanban.getId().toString()))
                .andExpect(jsonPath("$[0].title").value("Job hunt 2026"))
                .andExpect(jsonPath("$[0].columns.length()").value(4))
                .andExpect(jsonPath("$[0].columns[0].name").value("Applied"))
                .andExpect(jsonPath("$[0].columns[0].count").value(0))
                .andExpect(jsonPath("$[0].columns[3].name").value("Offer"));

        mockMvc.perform(get("/api/kanban").header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    // ---------- POST /api/column/create ----------

    @Test
    void createColumn_withValidData_returns201AndAddsColumnAtTheEnd() throws Exception {

        String body = """
                { "kanbanId": "%s", "name": "Rejected" }
                """.formatted(kanban.getId());

        mockMvc.perform(post("/api/column/create")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.columnId").exists())
                .andExpect(jsonPath("$.name").value("Rejected"))
                .andExpect(jsonPath("$.count").value(0))
                .andExpect(jsonPath("$.position").value(4))
                .andExpect(jsonPath("$.kanban").doesNotExist());

        assertEquals(5, columnRepository.count());
    }

    @Test
    void createColumn_withBlankName_returns400() throws Exception {

        String body = """
                { "kanbanId": "%s", "name": "   " }
                """.formatted(kanban.getId());

        mockMvc.perform(post("/api/column/create")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.name").value("Column name cannot be blank"));

        assertEquals(4, columnRepository.count());
    }

    @Test
    void createColumn_withNameLongerThan30Characters_returns400() throws Exception {

        String body = """
                { "kanbanId": "%s", "name": "%s" }
                """.formatted(kanban.getId(), "a".repeat(31));

        mockMvc.perform(post("/api/column/create")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.name").value("Please make sure your column name is at most 30 characters."));
    }

    @Test
    void createColumn_onSomeoneElsesKanban_returns404AndDoesNotSave() throws Exception {

        String body = """
                { "kanbanId": "%s", "name": "Rejected" }
                """.formatted(kanban.getId());

        mockMvc.perform(post("/api/column/create")
                        .header("Authorization", "Bearer " + otherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$['Not found']").value(ColumnService.KANBAN_NOT_FOUND));

        assertEquals(4, columnRepository.count());
    }

    @Test
    void createColumn_withoutToken_isRejected() throws Exception {

        mockMvc.perform(post("/api/column/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kanbanId\": \"%s\", \"name\": \"Rejected\"}".formatted(kanban.getId())))
                .andExpect(status().isForbidden());

        assertEquals(4, columnRepository.count());
    }

    // ---------- PATCH /api/column/{id} ----------

    @Test
    void updateColumn_renamesTheColumn() throws Exception {

        UUID columnId = firstColumnId();

        mockMvc.perform(patch("/api/column/" + columnId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Sent\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.columnId").value(columnId.toString()))
                .andExpect(jsonPath("$.name").value("Sent"))
                .andExpect(jsonPath("$.position").value(0));

        assertEquals("Sent", columnRepository.findById(columnId).orElseThrow().getColumnName());
    }

    @Test
    void updateColumn_withBlankName_returns400AndKeepsTheOldName() throws Exception {

        UUID columnId = firstColumnId();

        mockMvc.perform(patch("/api/column/" + columnId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.name").value("Column name cannot be blank"));

        assertEquals("Applied", columnRepository.findById(columnId).orElseThrow().getColumnName());
    }

    @Test
    void updateColumn_ownedBySomeoneElse_returns404() throws Exception {

        UUID columnId = firstColumnId();

        mockMvc.perform(patch("/api/column/" + columnId)
                        .header("Authorization", "Bearer " + otherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Hacked\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$['Not found']").value(ColumnService.COLUMN_NOT_FOUND));

        assertEquals("Applied", columnRepository.findById(columnId).orElseThrow().getColumnName());
    }

    @Test
    void updateColumn_withInvalidId_returns400() throws Exception {

        mockMvc.perform(patch("/api/column/not-a-uuid")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Sent\"}"))
                .andExpect(status().isBadRequest());
    }

    // ---------- DELETE /api/column/{id} ----------

    @Test
    void deleteColumn_returns204AndRemovesOnlyThatColumn() throws Exception {

        UUID columnId = firstColumnId();

        mockMvc.perform(delete("/api/column/" + columnId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        assertFalse(columnRepository.existsById(columnId));
        assertEquals(3, columnRepository.count());
        assertTrue(kanbanRepository.existsById(kanban.getId()));
    }

    @Test
    void deleteColumn_ownedBySomeoneElse_returns404AndKeepsIt() throws Exception {

        UUID columnId = firstColumnId();

        mockMvc.perform(delete("/api/column/" + columnId)
                        .header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isNotFound());

        assertTrue(columnRepository.existsById(columnId));
    }

    @Test
    void deleteColumn_thatDoesNotExist_returns404() throws Exception {

        mockMvc.perform(delete("/api/column/" + UUID.randomUUID())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    // ---------- PATCH /api/column/{id}/position ----------

    @Test
    void moveColumn_movesTheColumnAndReturnsTheNewOrder() throws Exception {

        UUID applied = firstColumnId();

        mockMvc.perform(patch("/api/column/" + applied + "/position")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"position\": 2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].name").value("Interviewed"))
                .andExpect(jsonPath("$[0].position").value(0))
                .andExpect(jsonPath("$[1].name").value("Followed up"))
                .andExpect(jsonPath("$[2].name").value("Applied"))
                .andExpect(jsonPath("$[2].position").value(2))
                .andExpect(jsonPath("$[3].name").value("Offer"));

        assertEquals(List.of("Interviewed", "Followed up", "Applied", "Offer"), namesInOrder());
    }

    @Test
    void moveColumn_pastTheEnd_movesItToTheEnd() throws Exception {

        mockMvc.perform(patch("/api/column/" + firstColumnId() + "/position")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"position\": 99}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[3].name").value("Applied"))
                .andExpect(jsonPath("$[3].position").value(3));
    }

    @Test
    void moveColumn_withNegativeOrMissingPosition_returns400() throws Exception {

        UUID columnId = firstColumnId();

        mockMvc.perform(patch("/api/column/" + columnId + "/position")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"position\": -1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.position").value("Position cannot be negative"));

        mockMvc.perform(patch("/api/column/" + columnId + "/position")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.position").value("Position cannot be empty"));

        assertEquals(List.of("Applied", "Interviewed", "Followed up", "Offer"), namesInOrder());
    }

    @Test
    void moveColumn_ownedBySomeoneElse_returns404AndKeepsTheOrder() throws Exception {

        mockMvc.perform(patch("/api/column/" + firstColumnId() + "/position")
                        .header("Authorization", "Bearer " + otherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"position\": 3}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$['Not found']").value(ColumnService.COLUMN_NOT_FOUND));

        assertEquals(List.of("Applied", "Interviewed", "Followed up", "Offer"), namesInOrder());
    }

    private List<String> namesInOrder() {
        return columnRepository.findAll().stream()
                .sorted(Comparator.comparingInt(ColumnEntity::getPosition))
                .map(ColumnEntity::getColumnName)
                .toList();
    }

    private UUID firstColumnId() {
        return columnRepository.findAll().stream()
                .filter(column -> column.getPosition() == 0)
                .findFirst()
                .orElseThrow()
                .getId();
    }
}
