package com.example.jobTracker.integrationTest;

import com.example.jobTracker.dtos.LoginRequest;
import com.example.jobTracker.repositories.IUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class UserControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private IUserRepository userRepository;

    private static final String URL = "/api/user/register";

    @BeforeEach
    void setUp() {
        userRepository.deleteAll();
    }

    // ---------- Happy path ----------

    @Test
    void registerUser_withValidData_returns201AndSavesUser() throws Exception {

        String body = """
                {
                    "username": "Test",
                    "email": "test@gmail.com",
                    "password": "Password123@"
                }
                """;

        mockMvc.perform(post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/user/register"))
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.username").value("Test"));

        assertTrue(userRepository.findByEmail("test@gmail.com").isPresent());
    }

    // ---------- Validation ----------

    @Test
    void registerUser_withUsernameLessThan4Characters_returns400() throws Exception {

        String body = """
                {
                    "username": "T",
                    "email": "test@gmail.com",
                    "password": "Password123@"
                }
                """;

        mockMvc.perform(post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.username")
                        .value("Please make sure your name is between 4-20 characters."));

        // Check that the user didn't get saved to the database
        assertEquals(0, userRepository.count());
    }

    @Test
    void registerUser_withInvalidEmail_returns400() throws Exception {

        String body = """
                {
                    "username": "Test",
                    "email": "test",
                    "password": "Password123@"
                }
                """;

        mockMvc.perform(post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.email")
                        .value("Invalid email"));

        // Check that the user didn't get saved to the database
        assertEquals(0, userRepository.count());
    }

    @Test
    void registerUser_withWeakPassword_returns400() throws Exception {

        String body = """
                {
                    "username": "Test",
                    "email": "test@gmail.com",
                    "password": "password"
                }
                """;

        mockMvc.perform(post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.password")
                        .value("Your password has to have all these criteria. At least one upper & lowercase, number, special symbol and 8 characters long."));

        // Check that the user didn't get saved to the database
        assertEquals(0, userRepository.count());
    }

    @Test
    void loginUser_withInvalidEmail_returns400() throws Exception {

        String body = """
                {
                  "email": "test@gmail.com",
                  "password": "Password123@"
                }
                """;

        mockMvc.perform(post("/api/user/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.['Invalid login']").value("Invalid email or password"));
    }
}
