package com.example.jobTracker.entities;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.UUID;

@Entity(name = "users")
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class UserEntity {

    @Id
    private final UUID id = UUID.randomUUID();
    private String username;

    @Column(unique = true)
    private String email;
    private String password;

    @Column(updatable = false)
    private final Date createdAt = new Date();

    @OneToMany
    @JoinColumn(name = "user_id")
    private List<KanbanEntity> kanbans;
}
