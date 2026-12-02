package com.example.jobTracker.dtos;

import com.example.jobTracker.entities.KanbanEntity;
import com.example.jobTracker.entities.UserEntity;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;
import java.util.UUID;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class UserResponse {

    private UUID id;
    private String username;
    private List<KanbanEntity> kanbans;

    public static UserResponse fromModel(UserEntity user) {
        return new UserResponse(
                user.getId(),
                user.getUsername(),
                user.getKanbans()
        );
    }
}
