package com.example.jobTracker.controllers;

import com.example.jobTracker.dtos.CreateUserRequest;
import com.example.jobTracker.dtos.GoogleLoginRequest;
import com.example.jobTracker.dtos.LoginRequest;
import com.example.jobTracker.dtos.UserResponse;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.security.ClientIpFilter;
import com.example.jobTracker.security.TurnstileVerifier;
import com.example.jobTracker.services.GoogleAuthService;
import com.example.jobTracker.services.UserService;
import jakarta.servlet.http.HttpServletRequest;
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
    private final GoogleAuthService googleAuthService;
    private final TurnstileVerifier turnstile;

    /** Needs a Turnstile token from the sign-up form's human check (when Turnstile is configured). */
    @PostMapping("/register")
    public ResponseEntity<?> registerUser(@RequestBody @Valid CreateUserRequest request, HttpServletRequest http) {
        turnstile.verify(request.getTurnstileToken(), ClientIpFilter.of(http));
        UserEntity user = userService.createUser(request);
        return ResponseEntity.created(URI.create("/api/user/register"))
                .body(UserResponse.fromModel(user));
    }

    @PostMapping("/login")
    public ResponseEntity<?> loginUser(@RequestBody LoginRequest request) {
        return ResponseEntity.ok().body(userService.signInUser(request));
    }

    /**
     * Sign in (or sign up) with Google: verifies the Google ID token and
     * returns this app's JWT, plus whether the account was just created.
     */
    @PostMapping("/google")
    public ResponseEntity<?> loginWithGoogle(@RequestBody @Valid GoogleLoginRequest request) {
        return ResponseEntity.ok().body(googleAuthService.signIn(request));
    }
}
