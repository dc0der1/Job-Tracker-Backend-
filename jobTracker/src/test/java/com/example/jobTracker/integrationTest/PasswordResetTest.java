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
import com.example.jobTracker.services.JwtService;
import com.example.jobTracker.services.PasswordResetService;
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

import java.time.Instant;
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

/** Forgot password: the email with the link, setting a new password, and what that does to other logins. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {"app.url=https://trackr.test", "email.support=support@trackr.test"})
class PasswordResetTest {

    private static final Pattern LINK = Pattern.compile("https://trackr\\.test/reset-password\\?token=([A-Za-z0-9_-]+)");
    private static final String NEW_PASSWORD = "NewPassword456!";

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

    private UserEntity user;
    /** Unique per test: the per-address email limit lives as long as the application. */
    private String email;

    @BeforeEach
    void setUp() {
        cleanUp();
        email = "reset-" + UUID.randomUUID() + "@example.com";
        user = userRepository.save(new UserEntity("Rosa", email, passwordEncoder.encode("OldPassword123@"), new ArrayList<>()));
    }

    @AfterEach
    void cleanUp() {
        documentRepository.deleteAll();
        folderRepository.deleteAll();
        jobRepository.deleteAll();
        columnRepository.deleteAll();
        kanbanRepository.deleteAll();
        userRepository.deleteAll();
    }

    private ResultActions forgot(String address) throws Exception {
        return mockMvc.perform(post("/api/user/password/forgot").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + address + "\"}"));
    }

    private ResultActions reset(String token, String password) throws Exception {
        return mockMvc.perform(post("/api/user/password/reset").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + token + "\",\"password\":\"" + password + "\"}"));
    }

    private ResultActions login(String password) throws Exception {
        return mockMvc.perform(post("/api/user/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"));
    }

    private List<Email> sentEmails() {
        ArgumentCaptor<Email> captor = ArgumentCaptor.forClass(Email.class);
        verify(emailSender, atLeast(0)).send(captor.capture());
        return captor.getAllValues();
    }

    /** Asks for a link and returns the token from the email. */
    private String requestToken() throws Exception {
        forgot(email).andExpect(status().isNoContent());
        Email sent = sentEmails().getLast();
        Matcher link = LINK.matcher(sent.text());
        assertThat(link.find()).as("link in: " + sent.text()).isTrue();
        assertThat(sent.html()).contains(link.group(0));
        return link.group(1);
    }

    @Test
    void forgot_emailsALink_andStoresOnlyAHashOfIt() throws Exception {
        String token = requestToken();

        Email sent = sentEmails().getLast();
        assertThat(sent.to()).isEqualTo(email);
        assertThat(sent.subject()).isEqualTo("Reset your Trackr password");
        assertThat(sent.text()).contains("Hi Rosa", "30 minutes", "support@trackr.test");
        assertThat(token).hasSizeGreaterThanOrEqualTo(43);

        UserEntity saved = userRepository.findById(user.getId()).orElseThrow();
        assertThat(saved.getPasswordResetTokenHash()).hasSize(64).isNotEqualTo(token).doesNotContain(token);
        assertThat(saved.getPasswordResetExpiresAt()).isBetween(Instant.now().plusSeconds(29 * 60), Instant.now().plusSeconds(31 * 60));
    }

    @Test
    void forgot_answersTheSame_forAnEmailWithoutAnAccount() throws Exception {
        forgot("nobody-" + UUID.randomUUID() + "@example.com").andExpect(status().isNoContent());
        assertThat(sentEmails()).isEmpty();
    }

    @Test
    void forgot_matchesTheEmail_ignoringCase() throws Exception {
        forgot(email.toUpperCase()).andExpect(status().isNoContent());
        assertThat(sentEmails()).singleElement().extracting(Email::to).isEqualTo(email);
    }

    @Test
    void forgot_aGoogleAccount_getsHowToSignIn_insteadOfALink() throws Exception {
        user.setPassword(null);
        userRepository.save(user);

        forgot(email).andExpect(status().isNoContent());

        Email sent = sentEmails().getLast();
        assertThat(sent.subject()).isEqualTo("How to sign in to Trackr");
        assertThat(sent.text()).contains("Continue with Google").doesNotContain("reset-password");
        assertThat(userRepository.findById(user.getId()).orElseThrow().getPasswordResetTokenHash()).isNull();
    }

    @Test
    void forgot_sendsAtMostThreeEmailsAnHour_toOneAddress() throws Exception {
        for (int i = 0; i < 5; i++) forgot(email).andExpect(status().isNoContent());
        assertThat(sentEmails()).hasSize(3);
    }

    @Test
    void forgot_stillAnswersTheSame_whenTheEmailCantBeSent() throws Exception {
        doThrow(new EmailException("Resend is down")).when(emailSender).send(any());
        forgot(email).andExpect(status().isNoContent());
    }

    @Test
    void forgot_needsAValidEmail() throws Exception {
        forgot("not-an-email").andExpect(status().isBadRequest()).andExpect(jsonPath("$.email").value("Invalid email"));
    }

    @Test
    void reset_setsThePassword_logsIn_andEndsOtherLogins() throws Exception {
        String oldLogin = jwtService.generateToken(user);
        mockMvc.perform(get("/api/account").header("Authorization", "Bearer " + oldLogin)).andExpect(status().isOk());
        // Login tokens count whole seconds; make sure the old one is from an earlier second.
        Thread.sleep(1100);
        String token = requestToken();

        String body = reset(token, NEW_PASSWORD).andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(user.getId().toString()))
                .andReturn().getResponse().getContentAsString();
        String newLogin = body.replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");

        // The login from before the change is over; the one from the reset works.
        mockMvc.perform(get("/api/account").header("Authorization", "Bearer " + oldLogin)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/account").header("Authorization", "Bearer " + newLogin)).andExpect(status().isOk());

        login("OldPassword123@").andExpect(status().isBadRequest());
        login(NEW_PASSWORD).andExpect(status().isOk());

        Email changed = sentEmails().getLast();
        assertThat(changed.subject()).isEqualTo("Your Trackr password was changed");
        assertThat(changed.to()).isEqualTo(email);
    }

    @Test
    void reset_linkWorksOnce() throws Exception {
        String token = requestToken();
        reset(token, NEW_PASSWORD).andExpect(status().isOk());
        reset(token, "AnotherPassword789!").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.reset").value(PasswordResetService.INVALID_LINK));
        login(NEW_PASSWORD).andExpect(status().isOk());
    }

    @Test
    void reset_onlyTheNewestLinkWorks() throws Exception {
        String first = requestToken();
        String second = requestToken();
        reset(first, NEW_PASSWORD).andExpect(status().isBadRequest());
        reset(second, NEW_PASSWORD).andExpect(status().isOk());
    }

    @Test
    void reset_expiredLink_isRefused() throws Exception {
        String token = requestToken();
        UserEntity saved = userRepository.findById(user.getId()).orElseThrow();
        saved.setPasswordResetExpiresAt(Instant.now().minusSeconds(1));
        userRepository.save(saved);

        reset(token, NEW_PASSWORD).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.reset").value(PasswordResetService.INVALID_LINK));
        login("OldPassword123@").andExpect(status().isOk());
    }

    @Test
    void reset_unknownToken_isRefused() throws Exception {
        reset("made-up-token", NEW_PASSWORD).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.reset").value(PasswordResetService.INVALID_LINK));
    }

    @Test
    void reset_needsAStrongPassword_andKeepsTheLink() throws Exception {
        String token = requestToken();
        reset(token, "weak").andExpect(status().isBadRequest()).andExpect(jsonPath("$.password").exists());
        reset(token, NEW_PASSWORD).andExpect(status().isOk());
    }
}
