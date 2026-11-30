package com.example.jobTracker.dtos;

import com.example.jobTracker.entities.UserEntity;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
@AllArgsConstructor
public class UserResponse {
    private UUID id;
    private String username;

    public static UserResponse fromModel(UserEntity user) {
        return new UserResponse(
                user.getId(),
                user.getUsername()
        );
    }
}
