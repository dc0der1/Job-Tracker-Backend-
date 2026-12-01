package com.example.jobTracker.servicesTest;

import com.example.jobTracker.dtos.CreateUserRequest;
import com.example.jobTracker.dtos.LoginRequest;
import com.example.jobTracker.dtos.LoginResponse;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.exceptions.InvalidLoginException;
import com.example.jobTracker.exceptions.UserAlreadyExistsException;
import com.example.jobTracker.exceptions.UserNotFoundException;
import com.example.jobTracker.repositories.IUserRepository;
import com.example.jobTracker.services.JwtService;
import com.example.jobTracker.services.UserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.ArrayList;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class UserServiceTest {

    @InjectMocks
    private UserService userService;

    @Mock
    private IUserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtService jwtService;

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

    // ---------- Exists by ID tests ----------

    @Test
    void findUserById_shouldThrowUserNotFoundException() {

        // Arrange
        UUID id = UUID.fromString("37cfa36e-f4f8-4706-99ec-c8194e1bb658");

        // Act
        when(userRepository.findById(id)).thenReturn(Optional.empty());

        UserNotFoundException exception = assertThrowsExactly(
                UserNotFoundException.class,
                () -> userService.findUserById(id)
        );

        // Verify
        assertEquals("No user found with this id", exception.getMessage());
    }

    @Test
    void findUserById_shouldReturnUserEntity_whenUserIdIsValid() {

        // Arrange
        UserEntity user = createEntity();

        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));

        // Act
        String result = userService.findUserById(user.getId()).getEmail();

        // Verify
        assertEquals(result, user.getEmail());
        verify(userRepository, atLeastOnce()).findById(user.getId());
    }

    // ---------- Sign in user method tests ----------

    @Test
    void signInUser_shouldThrowInvalidLoginException_whenEmailIsInvalid() {

        // Arrange
        LoginRequest request = createLoginRequest();

        // Act
        when(userRepository.findByEmail(request.getEmail())).thenReturn(Optional.empty());
        InvalidLoginException exception = assertThrowsExactly(
                InvalidLoginException.class, () -> userService.signInUser(request)
        );

        // Verify
        assertEquals("Invalid email or password", exception.getMessage());
    }

    @Test
    void signInUser_shouldThrowInvalidLoginException_whenPasswordIsInvalid() {

        // Arrange
        LoginRequest request = createLoginRequest();
        UserEntity user = createEntity();

        // Act
        when(userRepository.findByEmail(request.getEmail())).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(request.getPassword(), user.getPassword())).thenReturn(false);
        InvalidLoginException exception = assertThrowsExactly(
                InvalidLoginException.class, () -> userService.signInUser(request)
        );

        // Verify
        assertEquals("Invalid email or password", exception.getMessage());
    }

    @Test
    void signInUser_shouldReturnLoginResponse_whenEmailAndPasswordIsCorrect() {

        // Arrange
        LoginRequest request = createLoginRequest();
        UserEntity user = createEntity();

        // Act
        when(userRepository.findByEmail(request.getEmail())).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(request.getPassword(), user.getPassword())).thenReturn(true);
        UUID result = userService.signInUser(request).getUserId();

        // Verify
        assertEquals(result, user.getId());
    }

    private LoginRequest createLoginRequest() {
        return new LoginRequest(
                "test@gmail.com",
                "Password123@"
        );
    }

    private CreateUserRequest createRequest() {
        return new CreateUserRequest(
                "Test",
                "test@gmail.com",
                "Password123@"
        );
    }

    private UserEntity createEntity() {
        return new UserEntity(
                "Test",
                "test@gmail.com",
                "Password123@",
                new ArrayList<>()
        );
    }
}
