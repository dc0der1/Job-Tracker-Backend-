package com.example.jobTracker.controllersTest;

import com.example.jobTracker.controllers.KanbanController;
import com.example.jobTracker.dtos.CreateKanbanRequest;
import com.example.jobTracker.entities.KanbanEntity;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.exceptions.GlobalException;
import com.example.jobTracker.services.KanbanService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Unit test for KanbanController: no Spring context, no database, no security filter chain.
 * The service is mocked and the controller is driven through a standalone MockMvc so that
 * JSON (de)serialization, @Valid and @AuthenticationPrincipal are still exercised.
 */
@ExtendWith(MockitoExtension.class)
public class KanbanControllerUnitTest {

    private static final String URL = "/api/kanban/create";

    @Mock
    private KanbanService kanbanService;

    @InjectMocks
    private KanbanController kanbanController;

    private MockMvc mockMvc;
    private UserEntity user;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(kanbanController)
                .setControllerAdvice(new GlobalException())
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .build();

        user = new UserEntity("Test", "test@gmail.com", "Password123@", new ArrayList<>());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities())
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    // ---------- Happy path ----------

    @Test
    void createKanban_withValidData_returns201AndKanbanResponse() throws Exception {

        // Arrange
        KanbanEntity kanban = KanbanEntity.builder()
                .kanbanTitle("Job hunt 2026")
                .kanbanDescription("Tracking all my applications")
                .user(user)
                .build();

        when(kanbanService.createKanban(any(CreateKanbanRequest.class), eq(user))).thenReturn(kanban);

        String body = """
                {
                    "title": "Job hunt 2026",
                    "description": "Tracking all my applications"
                }
                """;

        // Act + Verify
        mockMvc.perform(post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", URL))
                .andExpect(jsonPath("$.kanbanId").value(kanban.getId().toString()))
                .andExpect(jsonPath("$.title").value("Job hunt 2026"))
                .andExpect(jsonPath("$.description").value("Tracking all my applications"))
                // The owner must never leak into the response
                .andExpect(jsonPath("$.user").doesNotExist());
    }

    @Test
    void createKanban_passesRequestBodyAndAuthenticatedUserToService() throws Exception {

        // Arrange
        when(kanbanService.createKanban(any(CreateKanbanRequest.class), any(UserEntity.class)))
                .thenReturn(KanbanEntity.builder().kanbanTitle("Job hunt 2026").user(user).build());

        String body = """
                {
                    "title": "Job hunt 2026",
                    "description": "Tracking all my applications"
                }
                """;

        // Act
        mockMvc.perform(post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated());

        // Verify
        ArgumentCaptor<CreateKanbanRequest> requestCaptor = ArgumentCaptor.forClass(CreateKanbanRequest.class);
        ArgumentCaptor<UserEntity> userCaptor = ArgumentCaptor.forClass(UserEntity.class);
        verify(kanbanService, times(1)).createKanban(requestCaptor.capture(), userCaptor.capture());

        assertEquals("Job hunt 2026", requestCaptor.getValue().getTitle());
        assertEquals("Tracking all my applications", requestCaptor.getValue().getDescription());
        assertSame(user, userCaptor.getValue());
    }

    // ---------- Validation ----------

    @Test
    void createKanban_withTitleLessThan4Characters_returns400() throws Exception {

        String body = """
                {
                    "title": "Job",
                    "description": "Too short"
                }
                """;

        mockMvc.perform(post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title")
                        .value("Please make sure your kanban title is between 4-50 characters"));

        verifyNoInteractions(kanbanService);
    }

    @Test
    void createKanban_withTitleLongerThan50Characters_returns400() throws Exception {

        String body = """
                {
                    "title": "%s"
                }
                """.formatted("a".repeat(51));

        mockMvc.perform(post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title")
                        .value("Please make sure your kanban title is between 4-50 characters"));

        verifyNoInteractions(kanbanService);
    }

    @Test
    void createKanban_withMissingTitle_returns400() throws Exception {

        String body = """
                {
                    "description": "No title here"
                }
                """;

        mockMvc.perform(post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").exists());

        verifyNoInteractions(kanbanService);
    }

    @Test
    void createKanban_withBlankTitle_returns400() throws Exception {

        String body = """
                {
                    "title": "     "
                }
                """;

        mockMvc.perform(post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").exists());

        verifyNoInteractions(kanbanService);
    }

    // ---------- Errors ----------

    @Test
    void createKanban_whenServiceThrows_returns500() throws Exception {

        when(kanbanService.createKanban(any(CreateKanbanRequest.class), any(UserEntity.class)))
                .thenThrow(new RuntimeException("boom"));

        String body = """
                {
                    "title": "Job hunt 2026"
                }
                """;

        mockMvc.perform(post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error").value("Internal server error"));
    }
}
