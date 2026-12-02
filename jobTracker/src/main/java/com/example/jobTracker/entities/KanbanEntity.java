package com.example.jobTracker.entities;

import jakarta.persistence.*;
import lombok.*;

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

    @ManyToOne
    @JoinColumn(name = "user_id")
    private UserEntity user;
}
