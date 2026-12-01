package com.example.jobTracker.controllers;

import com.example.jobTracker.dtos.CreateUserRequest;
import com.example.jobTracker.dtos.LoginRequest;
import com.example.jobTracker.dtos.UserResponse;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.services.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @PostMapping("/register")
    public ResponseEntity<?> registerUser(@RequestBody @Valid CreateUserRequest request) {
        UserEntity user = userService.createUser(request);
        return ResponseEntity.created(URI.create("/api/user/register"))
                .body(UserResponse.fromModel(user));
    }

    @PostMapping("/login")
    public ResponseEntity<?> loginUser(@RequestBody LoginRequest request) {
        return ResponseEntity.ok().body(userService.signInUser(request));
    }
}
