package com.example.jobTracker.servicesTest;

import com.example.jobTracker.dtos.CreateUserRequest;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.exceptions.UserAlreadyExistsException;
import com.example.jobTracker.repositories.IUserRepository;
import com.example.jobTracker.services.UserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class UserServiceTest {

    @InjectMocks
    private UserService userService;

    @Mock
    private IUserRepository userRepository;


    @Test
    void createUser_throwsUserAlreadyExistsException_whenEmailTaken() {

        // Arrange
        CreateUserRequest request = createRequest();

        UserEntity user = new UserEntity(
                request.getUsername(),
                request.getEmail(),
                request.getPassword(),
                new ArrayList<>()
        );

        // Act
        when(userRepository.findByEmail("test@gmail.com"))
                .thenReturn(Optional.of(user));

        UserAlreadyExistsException ex = assertThrowsExactly(
                UserAlreadyExistsException.class,
                () -> userService.createUser(request)
        );

        assertEquals("This email is already taken!", ex.getMessage());

        // Verify
        verify(userRepository, never()).save(any(UserEntity.class));
    }

    @Test
    void createUser_shouldSaveTheUserToTheDatabase() {

        // Arrange
        CreateUserRequest request = createRequest();

        when(userRepository.findByEmail(request.getEmail())).thenReturn(Optional.empty());

        // Act
        UserEntity result = userService.createUser(request);

        // Verify
        verify(userRepository, atLeastOnce()).save(any(UserEntity.class));

        assertEquals(request.getUsername(), result.getUsername());
        assertEquals(request.getEmail(), result.getEmail());
    }

    private CreateUserRequest createRequest() {
        return new CreateUserRequest(
                "Test",
                "test@gmail.com",
                "Password123@"
        );
    }
}
