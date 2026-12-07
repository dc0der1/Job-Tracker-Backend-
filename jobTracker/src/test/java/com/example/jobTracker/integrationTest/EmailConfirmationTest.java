package com.example.jobTracker.integrationTest;

import com.example.jobTracker.email.Email;
import com.example.jobTracker.email.EmailException;
import com.example.jobTracker.email.EmailSender;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.repositories.IColumnRepository;
import com.example.jobTracker.repositories.IDocumentRepository;
import com.example.jobTracker.repositories.IFolderRepository;
import com.example.jobTracker.repositories.IJobRepository;
import com.example.jobTracker.repositories.IKanbanRepository;
import com.example.jobTracker.repositories.IUserRepository;
import com.example.jobTracker.services.EmailConfirmationService;
import com.example.jobTracker.services.JwtService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** "Confirm your email" after a password sign-up, and what waits for it. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {"app.url=https://trackr.test", "email.support=support@trackr.test"})
class EmailConfirmationTest {

    private static final Pattern LINK = Pattern.compile("https://trackr\\.test/confirm-email\\?token=([A-Za-z0-9_-]+)");
    private static final String PASSWORD = "Password123!";

    @Autowired private MockMvc mockMvc;
    @Autowired private IUserRepository userRepository;
    @Autowired private IKanbanRepository kanbanRepository;
    @Autowired private IColumnRepository columnRepository;
    @Autowired private IJobRepository jobRepository;
    @Autowired private IFolderRepository folderRepository;
    @Autowired private IDocumentRepository documentRepository;
    @Autowired private JwtService jwtService;
    @Autowired private PasswordEncoder passwordEncoder;
    @MockitoBean private EmailSender emailSender;

    private String email;

    @BeforeEach
    @AfterEach
    void cleanUp() {
        documentRepository.deleteAll();
        folderRepository.deleteAll();
        jobRepository.deleteAll();
        columnRepository.deleteAll();
        kanbanRepository.deleteAll();
        userRepository.deleteAll();
        email = "confirm-" + UUID.randomUUID() + "@example.com";
    }

    private ResultActions register() throws Exception {
        return mockMvc.perform(post("/api/user/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"Rosa\",\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"));
    }

    private ResultActions confirm(String token) throws Exception {
        return mockMvc.perform(post("/api/user/email/confirm").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + token + "\"}"));
    }

    private UserEntity user() {
        return userRepository.findByEmail(email).orElseThrow();
    }

    private String bearer() {
        return "Bearer " + jwtService.generateToken(user());
    }

    private List<Email> sentEmails() {
        ArgumentCaptor<Email> captor = ArgumentCaptor.forClass(Email.class);
        verify(emailSender, atLeast(0)).send(captor.capture());
        return captor.getAllValues();
    }

    private String tokenFromLastEmail() {
        Email sent = sentEmails().getLast();
        Matcher link = LINK.matcher(sent.text());
        assertThat(link.find()).as("link in: " + sent.text()).isTrue();
        assertThat(sent.html()).contains(link.group(0));
        return link.group(1);
    }

    @Test
    void signUp_emailsAConfirmationLink_andTheAccountStartsUnconfirmed() throws Exception {
        register().andExpect(status().isCreated());

        Email sent = sentEmails().getLast();
        assertThat(sent.to()).isEqualTo(email);
        assertThat(sent.subject()).isEqualTo("Confirm your email for Trackr");
        assertThat(sent.text()).contains("Hi Rosa", "support@trackr.test");
        String token = tokenFromLastEmail();
        assertThat(user().isEmailConfirmed()).isFalse();
        assertThat(user().getEmailConfirmTokenHash()).hasSize(64).isNotEqualTo(token);

        mockMvc.perform(get("/api/account").header("Authorization", bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.emailConfirmed").value(false));
    }

    @Test
    void signUp_stillWorks_whenTheEmailCantBeSent() throws Exception {
        doThrow(new EmailException("Resend is down")).when(emailSender).send(any());
        register().andExpect(status().isCreated());
        assertThat(user().isEmailConfirmed()).isFalse();
    }

    @Test
    void theLink_confirmsTheEmail_once() throws Exception {
        register();
        String token = tokenFromLastEmail();

        confirm(token).andExpect(status().isNoContent());
        assertThat(user().isEmailConfirmed()).isTrue();
        assertThat(user().getEmailConfirmTokenHash()).isNull();
        mockMvc.perform(get("/api/account").header("Authorization", bearer()))
                .andExpect(jsonPath("$.emailConfirmed").value(true));

        confirm(token).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.confirm").value(EmailConfirmationService.INVALID_LINK));
    }

    @Test
    void anUnknownLink_isRefused() throws Exception {
        confirm("made-up-token").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.confirm").value(EmailConfirmationService.INVALID_LINK));
    }

    @Test
    void aNewLink_replacesTheOldOne() throws Exception {
        register();
        String first = tokenFromLastEmail();
        mockMvc.perform(post("/api/account/email/confirmation").header("Authorization", bearer()))
                .andExpect(status().isNoContent());
        String second = tokenFromLastEmail();

        confirm(first).andExpect(status().isBadRequest());
        confirm(second).andExpect(status().isNoContent());
    }

    @Test
    void askingForALink_whenAlreadyConfirmed_sendsNothing() throws Exception {
        userRepository.save(new UserEntity("Rosa", email, passwordEncoder.encode(PASSWORD), new ArrayList<>()));
        mockMvc.perform(post("/api/account/email/confirmation").header("Authorization", bearer()))
                .andExpect(status().isNoContent());
        assertThat(sentEmails()).isEmpty();
    }

    @Test
    void askingForALink_needsALogin() throws Exception {
        mockMvc.perform(post("/api/account/email/confirmation")).andExpect(status().isForbidden());
    }

    @Test
    void accountsFromBeforeConfirmation_countAsConfirmed() {
        UserEntity existing = userRepository.save(new UserEntity("Old", email, "x", new ArrayList<>()));
        assertThat(userRepository.findById(existing.getId()).orElseThrow().isEmailConfirmed()).isTrue();
    }

    @Test
    void resettingThePasswordByEmail_confirmsTheEmail() throws Exception {
        register();
        mockMvc.perform(post("/api/user/password/forgot").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\"}")).andExpect(status().isNoContent());
        Matcher link = Pattern.compile("reset-password\\?token=([A-Za-z0-9_-]+)").matcher(sentEmails().getLast().text());
        assertThat(link.find()).isTrue();

        mockMvc.perform(post("/api/user/password/reset").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + link.group(1) + "\",\"password\":\"NewPassword456!\"}")).andExpect(status().isOk());
        assertThat(user().isEmailConfirmed()).isTrue();
    }
}
