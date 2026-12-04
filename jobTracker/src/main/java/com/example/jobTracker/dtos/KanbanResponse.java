package com.example.jobTracker.dtos;

import com.example.jobTracker.entities.ColumnEntity;
import com.example.jobTracker.entities.KanbanEntity;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class KanbanResponse {

    private UUID kanbanId;
    private String title;
    private String description;
    /** Beyond the free plan's limits: can only be deleted. Its jobs aren't sent. */
    private boolean locked;
    private List<ColumnResponse> columns;

    public static KanbanResponse fromModel(KanbanEntity kanban) {
        List<ColumnResponse> columns = kanban.getColumns() == null
                ? List.of()
                : kanban.getColumns().stream()
                        .sorted(Comparator.comparingInt(ColumnEntity::getPosition))
                        .map(column -> kanban.isLocked() ? ColumnResponse.withoutJobs(column) : ColumnResponse.fromModel(column))
                        .toList();

        return new KanbanResponse(
                kanban.getId(),
                kanban.getKanbanTitle(),
                kanban.getKanbanDescription(),
                kanban.isLocked(),
                columns
        );
    }
}
