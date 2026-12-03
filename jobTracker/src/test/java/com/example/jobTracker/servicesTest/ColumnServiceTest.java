package com.example.jobTracker.servicesTest;

import com.example.jobTracker.dtos.CreateColumnRequest;
import com.example.jobTracker.dtos.MoveColumnRequest;
import com.example.jobTracker.dtos.UpdateColumnRequest;
import com.example.jobTracker.entities.ColumnEntity;
import com.example.jobTracker.entities.KanbanEntity;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.exceptions.ColumnNotFoundException;
import com.example.jobTracker.exceptions.KanbanNotFoundException;
import com.example.jobTracker.repositories.IColumnRepository;
import com.example.jobTracker.repositories.IKanbanRepository;
import com.example.jobTracker.services.ColumnService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class ColumnServiceTest {

    @InjectMocks
    private ColumnService columnService;

    @Mock
    private IColumnRepository columnRepository;

    @Mock
    private IKanbanRepository kanbanRepository;

    private UserEntity user;
    private KanbanEntity kanban;

    @BeforeEach
    void setUp() {
        user = new UserEntity("Test", "test@gmail.com", "Password123@", new ArrayList<>());
        kanban = KanbanEntity.builder().kanbanTitle("Job hunt 2026").user(user).build();
    }

    // ---------- Create ----------

    @Test
    void createColumn_shouldSaveColumnOnTheUsersKanbanAfterTheLastColumn() {

        // Arrange
        kanban.addColumn(ColumnEntity.builder().columnName("Applied").position(0).build());
        kanban.addColumn(ColumnEntity.builder().columnName("Interviewed").position(1).build());

        when(kanbanRepository.findByIdAndUserId(kanban.getId(), user.getId())).thenReturn(Optional.of(kanban));
        when(columnRepository.save(any(ColumnEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        // Act
        ColumnEntity result = columnService.createColumn(new CreateColumnRequest(kanban.getId(), "  Rejected  "), user);

        // Verify
        ArgumentCaptor<ColumnEntity> captor = ArgumentCaptor.forClass(ColumnEntity.class);
        verify(columnRepository, times(1)).save(captor.capture());

        ColumnEntity saved = captor.getValue();
        assertEquals("Rejected", saved.getColumnName());
        assertEquals(2, saved.getPosition());
        assertEquals(0, saved.getCount());
        assertSame(kanban, saved.getKanban());
        assertSame(saved, result);
    }

    @Test
    void createColumn_onEmptyKanban_shouldUsePositionZero() {

        // Arrange
        when(kanbanRepository.findByIdAndUserId(kanban.getId(), user.getId())).thenReturn(Optional.of(kanban));
        when(columnRepository.save(any(ColumnEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        // Act
        ColumnEntity result = columnService.createColumn(new CreateColumnRequest(kanban.getId(), "Applied"), user);

        // Verify
        assertEquals(0, result.getPosition());
    }

    @Test
    void createColumn_shouldThrowKanbanNotFoundException_whenKanbanIsMissingOrNotOwned() {

        // Arrange
        UUID kanbanId = UUID.randomUUID();
        when(kanbanRepository.findByIdAndUserId(kanbanId, user.getId())).thenReturn(Optional.empty());

        // Act
        KanbanNotFoundException exception = assertThrowsExactly(
                KanbanNotFoundException.class,
                () -> columnService.createColumn(new CreateColumnRequest(kanbanId, "Applied"), user)
        );

        // Verify
        assertEquals(ColumnService.KANBAN_NOT_FOUND, exception.getMessage());
        verify(columnRepository, never()).save(any(ColumnEntity.class));
    }

    // ---------- Update ----------

    @Test
    void updateColumn_shouldRenameTheColumn() {

        // Arrange
        ColumnEntity column = ColumnEntity.builder().columnName("Applied").position(0).kanban(kanban).build();
        when(columnRepository.findByIdAndKanbanUserId(column.getId(), user.getId())).thenReturn(Optional.of(column));
        when(columnRepository.save(column)).thenReturn(column);

        // Act
        ColumnEntity result = columnService.updateColumn(column.getId(), new UpdateColumnRequest(" Sent "), user);

        // Verify
        assertEquals("Sent", result.getColumnName());
        assertEquals(0, result.getPosition());
        verify(columnRepository, times(1)).save(column);
    }

    @Test
    void updateColumn_shouldThrowColumnNotFoundException_whenColumnIsMissingOrNotOwned() {

        // Arrange
        UUID columnId = UUID.randomUUID();
        when(columnRepository.findByIdAndKanbanUserId(columnId, user.getId())).thenReturn(Optional.empty());

        // Act
        ColumnNotFoundException exception = assertThrowsExactly(
                ColumnNotFoundException.class,
                () -> columnService.updateColumn(columnId, new UpdateColumnRequest("Sent"), user)
        );

        // Verify
        assertEquals(ColumnService.COLUMN_NOT_FOUND, exception.getMessage());
        verify(columnRepository, never()).save(any(ColumnEntity.class));
    }

    // ---------- Move ----------

    @Test
    void moveColumn_shouldInsertAtTheNewIndexAndRenumberWithoutGaps() {

        // Arrange: positions have a gap (as after a delete)
        ColumnEntity applied = ColumnEntity.builder().columnName("Applied").position(0).build();
        ColumnEntity interviewed = ColumnEntity.builder().columnName("Interviewed").position(2).build();
        ColumnEntity offer = ColumnEntity.builder().columnName("Offer").position(5).build();
        kanban.addColumn(applied);
        kanban.addColumn(interviewed);
        kanban.addColumn(offer);
        when(columnRepository.findByIdAndKanbanUserId(offer.getId(), user.getId())).thenReturn(Optional.of(offer));
        when(columnRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        // Act
        List<ColumnEntity> result = columnService.moveColumn(offer.getId(), new MoveColumnRequest(0), user);

        // Verify
        assertEquals(List.of(offer, applied, interviewed), result);
        assertEquals(List.of(0, 1, 2), result.stream().map(ColumnEntity::getPosition).toList());
    }

    @Test
    void moveColumn_shouldClampAPositionPastTheEnd() {

        // Arrange
        ColumnEntity applied = ColumnEntity.builder().columnName("Applied").position(0).build();
        ColumnEntity offer = ColumnEntity.builder().columnName("Offer").position(1).build();
        kanban.addColumn(applied);
        kanban.addColumn(offer);
        when(columnRepository.findByIdAndKanbanUserId(applied.getId(), user.getId())).thenReturn(Optional.of(applied));
        when(columnRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        // Act
        List<ColumnEntity> result = columnService.moveColumn(applied.getId(), new MoveColumnRequest(10), user);

        // Verify
        assertEquals(List.of(offer, applied), result);
        assertEquals(1, applied.getPosition());
    }

    @Test
    void moveColumn_shouldThrowColumnNotFoundException_whenColumnIsMissingOrNotOwned() {

        // Arrange
        UUID columnId = UUID.randomUUID();
        when(columnRepository.findByIdAndKanbanUserId(columnId, user.getId())).thenReturn(Optional.empty());

        // Act + Verify
        assertThrowsExactly(ColumnNotFoundException.class,
                () -> columnService.moveColumn(columnId, new MoveColumnRequest(0), user));
        verify(columnRepository, never()).saveAll(anyList());
    }

    // ---------- Delete ----------

    @Test
    void deleteColumn_shouldRemoveColumnFromKanbanAndDeleteIt() {

        // Arrange
        ColumnEntity column = ColumnEntity.builder().columnName("Applied").build();
        kanban.addColumn(column);
        when(columnRepository.findByIdAndKanbanUserId(column.getId(), user.getId())).thenReturn(Optional.of(column));

        // Act
        columnService.deleteColumn(column.getId(), user);

        // Verify
        assertFalse(kanban.getColumns().contains(column));
        verify(columnRepository, times(1)).delete(column);
    }

    @Test
    void deleteColumn_shouldThrowColumnNotFoundException_whenColumnIsMissingOrNotOwned() {

        // Arrange
        UUID columnId = UUID.randomUUID();
        when(columnRepository.findByIdAndKanbanUserId(columnId, user.getId())).thenReturn(Optional.empty());

        // Act + Verify
        assertThrowsExactly(ColumnNotFoundException.class, () -> columnService.deleteColumn(columnId, user));
        verify(columnRepository, never()).delete(any(ColumnEntity.class));
    }
}
