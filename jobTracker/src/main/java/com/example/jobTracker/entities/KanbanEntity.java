package com.example.jobTracker.entities;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Entity(name = "kanbans")
@Getter
@Setter
public class KanbanEntity {

    @Id
    private final UUID id = UUID.randomUUID();
    private String kanbanTitle;
    private String kanbanDescription;

    @ManyToOne
    @JoinColumn(name = "user_id")
    private UserEntity user;
}
