package com.example.jobTracker.repositoriesTest;

import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.repositories.IUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

import static org.assertj.core.api.Assertions.assertThat;
import java.util.ArrayList;

@DataJpaTest
public class UserRepositoryTest {

    @Autowired
    private IUserRepository userRepository;

    @Test
    void itShouldCheckIfUserExistsByEmail() {

        // Arrange
        UserEntity user = new UserEntity(
                "Test",
                "test@gmail.com",
                "Password123@",
                new ArrayList<>()
        );
        userRepository.save(user);

        // Act
        boolean exists = userRepository.findByEmail(user.getEmail()).isPresent();

        // Verify
        assertThat(exists).isTrue();
    }
}
