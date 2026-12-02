package com.example.jobTracker.dtos;

import com.example.jobTracker.entities.KanbanEntity;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class KanbanResponse {

    private UUID kanbanId;
    private String title;
    private String description;

    public static KanbanResponse fromModel(KanbanEntity kanban) {
        return new KanbanResponse(
                kanban.getId(),
                kanban.getKanbanTitle(),
                kanban.getKanbanDescription()
        );
    }
}
