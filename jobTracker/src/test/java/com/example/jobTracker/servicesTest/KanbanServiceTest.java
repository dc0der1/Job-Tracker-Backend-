package com.example.jobTracker.servicesTest;

import com.example.jobTracker.dtos.CreateKanbanRequest;
import com.example.jobTracker.entities.KanbanEntity;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.repositories.IKanbanRepository;
import com.example.jobTracker.repositories.IUserRepository;
import com.example.jobTracker.services.KanbanService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.ArrayList;
import java.util.Optional;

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
}
