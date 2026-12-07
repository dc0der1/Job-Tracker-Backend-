package com.example.jobTracker.services;

import com.example.jobTracker.dtos.CreateUserRequest;
import com.example.jobTracker.dtos.LoginRequest;
import com.example.jobTracker.dtos.LoginResponse;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.exceptions.InvalidLoginException;
import com.example.jobTracker.exceptions.UserAlreadyExistsException;
import com.example.jobTracker.exceptions.UserNotFoundException;
import com.example.jobTracker.repositories.IUserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.bcrypt.BCrypt;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserService{

    private final IUserRepository userRepository;
    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder;
    private BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(12);

    public UserEntity createUser(CreateUserRequest request) {

        if (userRepository.findByEmail(request.getEmail()).isPresent()) {
            throw new UserAlreadyExistsException("This email is already taken!");
        }

        UserEntity user = new UserEntity
                (
                        request.getUsername(),
                        request.getEmail(),
                        encoder.encode(request.getPassword()),
                        new ArrayList<>()
                );

        // Confirmed by the link that's emailed after sign-up.
        user.setEmailConfirmed(false);
        userRepository.save(user);

        return user;
    }

    public LoginResponse signInUser(LoginRequest request) {

        UserEntity user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new InvalidLoginException("Invalid email or password"));

        // Accounts created with Google have no password to log in with.
        if (user.getPassword() == null || !passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new InvalidLoginException("Invalid email or password");
        }

        return new LoginResponse(jwtService.generateToken(user), user.getId());
    }

    public UserEntity findUserById(UUID id) {
        
        Optional<UserEntity> user = Optional.of(userRepository.findById(id)
                .orElseThrow(() -> new UserNotFoundException("No user found with this id")));

        return user.get();
    }
}
