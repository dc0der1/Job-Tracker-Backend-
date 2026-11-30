package com.example.jobTracker.services;

import com.example.jobTracker.dtos.CreateUserRequest;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.exceptions.UserAlreadyExistsException;
import com.example.jobTracker.repositories.IUserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;

@Service
@RequiredArgsConstructor
public class UserService{

    private final IUserRepository userRepository;

    public UserEntity createUser(CreateUserRequest request) {

        if (userRepository.findByEmail(request.getEmail()).isPresent()) {
            throw new UserAlreadyExistsException("This email is already taken!");
        }

        UserEntity user = new UserEntity
                (
                        request.getUsername(),
                        request.getEmail(),
                        request.getPassword(),
                        new ArrayList<>()
                );

        userRepository.save(user);

        return user;
    }
}
