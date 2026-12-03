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
}
