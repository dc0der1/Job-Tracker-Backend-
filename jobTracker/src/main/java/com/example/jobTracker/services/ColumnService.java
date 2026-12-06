package com.example.jobTracker.services;

import com.example.jobTracker.exceptions.LockedException;
import com.example.jobTracker.dtos.CreateColumnRequest;
import com.example.jobTracker.dtos.MoveColumnRequest;
import com.example.jobTracker.dtos.UpdateColumnRequest;
import com.example.jobTracker.entities.ColumnColor;
import com.example.jobTracker.entities.ColumnEntity;
import com.example.jobTracker.entities.KanbanEntity;
import com.example.jobTracker.entities.Stage;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.exceptions.ColumnNotFoundException;
import com.example.jobTracker.exceptions.KanbanNotFoundException;
import com.example.jobTracker.repositories.IColumnRepository;
import com.example.jobTracker.repositories.IKanbanRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Create, rename, reorder and delete columns. Every operation is scoped to the
 * authenticated user: a board or column owned by someone else is reported as
 * "not found" so its existence isn't revealed.
 */
@Service
@RequiredArgsConstructor
public class ColumnService {

    public static final String KANBAN_NOT_FOUND = "No kanban found with this id";
    public static final String COLUMN_NOT_FOUND = "No column found with this id";

    private final IColumnRepository columnRepository;
    private final IKanbanRepository kanbanRepository;

    @Transactional
    public ColumnEntity createColumn(CreateColumnRequest request, UserEntity user) {

        KanbanEntity kanban = kanbanRepository.findByIdAndUserId(request.getKanbanId(), user.getId())
                .orElseThrow(() -> new KanbanNotFoundException(KANBAN_NOT_FOUND));
        if (kanban.isLocked()) throw new LockedException(LockedException.BOARD);

        // New columns go to the right of the existing ones.
        int nextPosition = kanban.getColumns().stream()
                .mapToInt(ColumnEntity::getPosition)
                .max()
                .orElse(-1) + 1;

        // The column owns the relationship (kanban_id), so setting it is enough to
        // link the two. It is deliberately not added to kanban.getColumns(): ids are
        // assigned up front, so save() merges and returns a *copy*, and having the
        // original in the collection as well would cascade a second insert.
        ColumnEntity column = ColumnEntity.builder()
                .columnName(request.getName().trim())
                .stage(Stage.guess(request.getName()))
                .color(ColumnColor.forPosition(nextPosition))
                .position(nextPosition)
                .kanban(kanban)
                .build();

        return columnRepository.save(column);
    }

    @Transactional
    public ColumnEntity updateColumn(UUID columnId, UpdateColumnRequest request, UserEntity user) {

        ColumnEntity column = findOwnedColumn(columnId, user);
        column.setColumnName(request.getName().trim());

        return columnRepository.save(column);
    }

    /** Sets the colour of the column's name chip. */
    @Transactional
    public ColumnEntity setColor(UUID columnId, ColumnColor color, UserEntity user) {

        ColumnEntity column = findOwnedColumn(columnId, user);
        column.setColor(color);

        return columnRepository.save(column);
    }

    /**
     * Sets what the column means for Insights. Jobs in the column count with
     * the new stage straight away; jobs that left it earlier keep what they had.
     */
    @Transactional
    public ColumnEntity setStage(UUID columnId, Stage stage, UserEntity user) {

        ColumnEntity column = findOwnedColumn(columnId, user);
        column.setStage(stage);

        return columnRepository.save(column);
    }

    /**
     * Moves a column to a new index on its board and renumbers every column
     * 0..n-1, so positions stay contiguous (deleting a column leaves gaps).
     *
     * @return the board's columns in their new order
     */
    @Transactional
    public List<ColumnEntity> moveColumn(UUID columnId, MoveColumnRequest request, UserEntity user) {

        ColumnEntity column = findOwnedColumn(columnId, user);

        List<ColumnEntity> ordered = new ArrayList<>(column.getKanban().getColumns());
        ordered.sort(Comparator.comparingInt(ColumnEntity::getPosition));
        ordered.removeIf(c -> c.getId().equals(column.getId()));
        ordered.add(Math.min(request.getPosition(), ordered.size()), column);

        for (int i = 0; i < ordered.size(); i++) {
            ordered.get(i).setPosition(i);
        }

        return columnRepository.saveAll(ordered);
    }

    @Transactional
    public void deleteColumn(UUID columnId, UserEntity user) {

        ColumnEntity column = findOwnedColumn(columnId, user);
        column.getKanban().removeColumn(column);
        columnRepository.delete(column);
    }

    private ColumnEntity findOwnedColumn(UUID columnId, UserEntity user) {
        ColumnEntity column = columnRepository.findByIdAndKanbanUserId(columnId, user.getId())
                .orElseThrow(() -> new ColumnNotFoundException(COLUMN_NOT_FOUND));
        if (column.getKanban().isLocked()) throw new LockedException(LockedException.BOARD);
        return column;
    }
}
