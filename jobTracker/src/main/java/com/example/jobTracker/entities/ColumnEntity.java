package com.example.jobTracker.entities;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity(name = "kanban_columns")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ColumnEntity {

    @Id
    private final UUID id = UUID.randomUUID();

    @Column(nullable = false)
    private String columnName;

    /** Number of jobs in this column. */
    @Builder.Default
    private int count = 0;

    /** Left-to-right order of the column on its board (0 = first). */
    @Builder.Default
    private int position = 0;

    /**
     * What being in this column means for an application, for Insights. Null
     * for columns from before stages existed: {@link #effectiveStage()} then
     * guesses from the name.
     */
    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private Stage stage;

    /**
     * The name chip's colour. Null for columns from before colours could be
     * picked: {@link #effectiveColor()} then goes by position, as it used to.
     */
    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private ColumnColor color;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "kanban_id", nullable = false)
    private KanbanEntity kanban;

    /**
     * The column's jobs, top to bottom. Deleting a column deletes its jobs.
     * Deliberately no orphanRemoval: a job moved to another column is removed
     * from this list, and orphanRemoval would delete it instead of moving it.
     */
    @Builder.Default
    @OneToMany(mappedBy = "column", cascade = CascadeType.REMOVE)
    @OrderBy("sortOrder ASC")
    private List<JobEntity> jobs = new ArrayList<>();

    /** The chip colour picked for the column, or the one for its position if none was. */
    public ColumnColor effectiveColor() {
        return color != null ? color : ColumnColor.forPosition(position);
    }

    /** The column's stage, or a guess from its name if none has been set. */
    public Stage effectiveStage() {
        return stage != null ? stage : Stage.guess(columnName);
    }
}
