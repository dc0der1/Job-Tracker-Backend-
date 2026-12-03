package com.example.jobTracker.servicesTest;

import com.example.jobTracker.dtos.CreateKanbanRequest;
import com.example.jobTracker.dtos.UpdateKanbanRequest;
import com.example.jobTracker.entities.ColumnEntity;
import com.example.jobTracker.entities.KanbanEntity;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.exceptions.KanbanNotFoundException;
import com.example.jobTracker.repositories.IKanbanRepository;
import com.example.jobTracker.repositories.IUserRepository;
import com.example.jobTracker.services.ColumnService;
import com.example.jobTracker.services.KanbanService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class KanbanServiceTest {

    @InjectMocks
    private KanbanService kanbanService;

    @Mock
    private IKanbanRepository kanbanRepository;

    @Mock
    private IUserRepository userRepository;

    // ---------- Happy path ----------

    @Test
    void createKanban_shouldSaveKanbanWithRequestDataAndUser() {

        // Arrange
        CreateKanbanRequest request = createRequest();
        UserEntity user = createUser();

        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(kanbanRepository.save(any(KanbanEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        // Act
        KanbanEntity result = kanbanService.createKanban(request, user);

        // Verify
        ArgumentCaptor<KanbanEntity> captor = ArgumentCaptor.forClass(KanbanEntity.class);
        verify(kanbanRepository, times(1)).save(captor.capture());

        KanbanEntity saved = captor.getValue();
        assertEquals(request.getTitle(), saved.getKanbanTitle());
        assertEquals(request.getDescription(), saved.getKanbanDescription());
        assertSame(user, saved.getUser());
        assertNotNull(saved.getId());

        assertSame(saved, result);
    }

    @Test
    void createKanban_shouldReturnWhatTheRepositorySaved() {

        // Arrange
        CreateKanbanRequest request = createRequest();
        UserEntity user = createUser();
        KanbanEntity persisted = KanbanEntity.builder()
                .kanbanTitle("Persisted")
                .kanbanDescription("From DB")
                .user(user)
                .build();

        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(kanbanRepository.save(any(KanbanEntity.class))).thenReturn(persisted);

        // Act
        KanbanEntity result = kanbanService.createKanban(request, user);

        // Verify
        assertSame(persisted, result);
    }

    @Test
    void createKanban_shouldAttachTheUserLoadedFromTheDatabase_notThePrincipal() {

        // Arrange
        CreateKanbanRequest request = createRequest();
        UserEntity principal = createUser();
        UserEntity dbUser = createUser();

        when(userRepository.findByEmail(principal.getEmail())).thenReturn(Optional.of(dbUser));
        when(kanbanRepository.save(any(KanbanEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        // Act
        KanbanEntity result = kanbanService.createKanban(request, principal);

        // Verify
        assertSame(dbUser, result.getUser());
        verify(userRepository, times(1)).findByEmail(principal.getEmail());
    }

    @Test
    void createKanban_shouldAllowNullDescription() {

        // Arrange
        CreateKanbanRequest request = new CreateKanbanRequest("Applications", null);
        UserEntity user = createUser();

        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(kanbanRepository.save(any(KanbanEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        // Act
        KanbanEntity result = kanbanService.createKanban(request, user);

        // Verify
        assertEquals("Applications", result.getKanbanTitle());
        assertNull(result.getKanbanDescription());
    }

    @Test
    void createKanban_shouldStartWithTheDefaultColumnsInOrder() {

        // Arrange
        UserEntity user = createUser();

        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(kanbanRepository.save(any(KanbanEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        // Act
        KanbanEntity result = kanbanService.createKanban(createRequest(), user);

        // Verify
        assertEquals(
                List.of("Applied", "Interviewed", "Followed up", "Offer"),
                result.getColumns().stream().map(ColumnEntity::getColumnName).toList()
        );
        for (int i = 0; i < result.getColumns().size(); i++) {
            ColumnEntity column = result.getColumns().get(i);
            assertEquals(i, column.getPosition());
            assertEquals(0, column.getCount());
            assertSame(result, column.getKanban());
        }
    }

    // ---------- Failure path ----------

    @Test
    void createKanban_shouldThrowUsernameNotFoundException_whenUserDoesNotExist() {

        // Arrange
        CreateKanbanRequest request = createRequest();
        UserEntity user = createUser();

        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.empty());

        // Act
        UsernameNotFoundException exception = assertThrowsExactly(
                UsernameNotFoundException.class,
                () -> kanbanService.createKanban(request, user)
        );

        // Verify
        assertEquals("User was not found!", exception.getMessage());
        verify(kanbanRepository, never()).save(any(KanbanEntity.class));
    }

    private CreateKanbanRequest createRequest() {
        return new CreateKanbanRequest(
                "Job hunt 2026",
                "Tracking all my applications"
        );
    }

    private UserEntity createUser() {
        return new UserEntity(
                "Test",
                "test@gmail.com",
                "Password123@",
                new ArrayList<>()
        );
    }

    // ---------- Get / update / delete ----------

    @Test
    void updateKanban_shouldTrimTheTitleAndStoreABlankDescriptionAsNull() {

        // Arrange
        UserEntity user = createUser();
        KanbanEntity kanban = KanbanEntity.builder().kanbanTitle("Old title").kanbanDescription("Old").user(user).build();
        when(kanbanRepository.findByIdAndUserId(kanban.getId(), user.getId())).thenReturn(Optional.of(kanban));
        when(kanbanRepository.save(kanban)).thenReturn(kanban);

        // Act
        KanbanEntity result = kanbanService.updateKanban(kanban.getId(), new UpdateKanbanRequest("  New title ", "   "), user);

        // Verify
        assertEquals("New title", result.getKanbanTitle());
        assertNull(result.getKanbanDescription());
    }

    @Test
    void updateKanban_shouldThrowKanbanNotFoundException_whenBoardIsMissingOrNotOwned() {

        UserEntity user = createUser();
        UUID kanbanId = UUID.randomUUID();
        when(kanbanRepository.findByIdAndUserId(kanbanId, user.getId())).thenReturn(Optional.empty());

        KanbanNotFoundException exception = assertThrowsExactly(KanbanNotFoundException.class,
                () -> kanbanService.updateKanban(kanbanId, new UpdateKanbanRequest("New title", null), user));
        assertEquals(ColumnService.KANBAN_NOT_FOUND, exception.getMessage());
        verify(kanbanRepository, never()).save(any(KanbanEntity.class));
    }

    @Test
    void deleteKanban_shouldDeleteTheUsersBoard() {

        UserEntity user = createUser();
        KanbanEntity kanban = KanbanEntity.builder().kanbanTitle("Job hunt").user(user).build();
        when(kanbanRepository.findByIdAndUserId(kanban.getId(), user.getId())).thenReturn(Optional.of(kanban));

        kanbanService.deleteKanban(kanban.getId(), user);

        verify(kanbanRepository, times(1)).delete(kanban);
    }

    @Test
    void deleteKanban_shouldThrowAndDeleteNothing_whenBoardIsMissingOrNotOwned() {

        UserEntity user = createUser();
        UUID kanbanId = UUID.randomUUID();
        when(kanbanRepository.findByIdAndUserId(kanbanId, user.getId())).thenReturn(Optional.empty());

        assertThrowsExactly(KanbanNotFoundException.class, () -> kanbanService.deleteKanban(kanbanId, user));
        verify(kanbanRepository, never()).delete(any(KanbanEntity.class));
    }

    @Test
    void getKanban_shouldThrowKanbanNotFoundException_whenBoardIsMissingOrNotOwned() {

        UserEntity user = createUser();
        UUID kanbanId = UUID.randomUUID();
        when(kanbanRepository.findByIdAndUserId(kanbanId, user.getId())).thenReturn(Optional.empty());

        assertThrowsExactly(KanbanNotFoundException.class, () -> kanbanService.getKanban(kanbanId, user));
    }
}
