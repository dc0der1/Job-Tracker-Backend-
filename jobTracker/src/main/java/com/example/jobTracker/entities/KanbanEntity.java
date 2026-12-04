package com.example.jobTracker.entities;

import jakarta.persistence.*;
import org.hibernate.annotations.ColumnDefault;

import java.time.Instant;
import lombok.*;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity(name = "kanbans")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class KanbanEntity {

    @Id
    private final UUID id = UUID.randomUUID();
    private String kanbanTitle;
    private String kanbanDescription;

    /** Null for boards made before this was recorded; they count as the oldest. */
    @Builder.Default
    @Column(updatable = false)
    private Instant createdAt = Instant.now();

    /**
     * Locked on the free plan: kept, and listed, but not usable until the
     * account has Premium again (see PlanLockService). Deleting is always allowed.
     * The default fills existing rows when the column is added.
     */
    @Builder.Default
    @ColumnDefault("false")
    @Column(nullable = false)
    private boolean locked = false;

    @ManyToOne
    @JoinColumn(name = "user_id")
    private UserEntity user;

    /** Columns are owned by the board: saving/deleting the board saves/deletes its columns. */
    @Builder.Default
    @OneToMany(mappedBy = "kanban", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position ASC")
    private List<ColumnEntity> columns = new ArrayList<>();

    /** Adds a column and keeps both sides of the relationship in sync. */
    public void addColumn(ColumnEntity column) {
        column.setKanban(this);
        columns.add(column);
    }

    /** Removes a column; orphanRemoval deletes it from the database. */
    public void removeColumn(ColumnEntity column) {
        columns.remove(column);
    }
}
