package com.example.jobTracker.integrationTest;

import com.example.jobTracker.billing.StripeApi;
import com.example.jobTracker.billing.StripeException;
import com.example.jobTracker.email.Email;
import com.example.jobTracker.email.EmailSender;
import com.example.jobTracker.entities.DocumentEntity;
import com.example.jobTracker.entities.DocumentType;
import com.example.jobTracker.entities.FolderEntity;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.repositories.IColumnRepository;
import com.example.jobTracker.repositories.IDocumentRepository;
import com.example.jobTracker.repositories.IFolderRepository;
import com.example.jobTracker.repositories.IJobRepository;
import com.example.jobTracker.repositories.IKanbanRepository;
import com.example.jobTracker.repositories.IUserRepository;
import com.example.jobTracker.services.AccountDeletionService;
import com.example.jobTracker.services.JwtService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** "Delete my account": everything goes, Stripe's customer too, and only when confirmed. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(FakeFileStorage.Config.class)
class AccountDeletionTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private FakeFileStorage storage;
    @Autowired private IUserRepository userRepository;
    @Autowired private IKanbanRepository kanbanRepository;
    @Autowired private IColumnRepository columnRepository;
    @Autowired private IJobRepository jobRepository;
    @Autowired private IFolderRepository folderRepository;
    @Autowired private IDocumentRepository documentRepository;
    @Autowired private JwtService jwtService;
    @MockitoBean private StripeApi stripe;
    @MockitoBean private EmailSender emailSender;

    private UserEntity user;
    private UserEntity other;
    private String token;
    private String otherToken;

    @BeforeEach
    void setUp() {
        cleanUp();
        user = userRepository.save(new UserEntity("Dana", "dana@example.com", "Password123@", new ArrayList<>()));
        other = userRepository.save(new UserEntity("Other", "other-del@example.com", "Password123@", new ArrayList<>()));
        token = jwtService.generateToken(user);
        otherToken = jwtService.generateToken(other);
        when(stripe.isEnabled()).thenReturn(true);
    }

    @AfterEach
    void cleanUp() {
        storage.objects.clear();
        documentRepository.deleteAll();
        folderRepository.deleteAll();
        jobRepository.deleteAll();
        columnRepository.deleteAll();
        kanbanRepository.deleteAll();
        userRepository.deleteAll();
    }

    private ResultActions post_(String path, String withToken, String body) throws Exception {
        return mockMvc.perform(post(path).header("Authorization", "Bearer " + withToken)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions deleteAccount(String typed) throws Exception {
        return post_("/api/account/delete", token, "{\"email\":\"" + typed + "\"}");
    }

    /** A board with a job, and a folder with a stored file. Returns the file's storage key. */
    private String fill(String withToken, UserEntity owner) throws Exception {
        String board = post_("/api/kanban/create", withToken, "{\"title\":\"Hunt\"}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String column = JsonPath.read(board, "$.columns[0].columnId");
        post_("/api/job/create", withToken, "{\"columnId\":\"" + column + "\",\"company\":\"Spotify\",\"position\":\"Intern\"}")
                .andExpect(status().isCreated());
        String folderBody = post_("/api/folder/create", withToken, "{\"name\":\"CVs\"}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        FolderEntity folder = folderRepository.findById(UUID.fromString(JsonPath.read(folderBody, "$.folderId"))).orElseThrow();
        String key = "documents/" + owner.getId() + "/" + UUID.randomUUID();
        storage.objects.put(key, new byte[] {1});
        documentRepository.save(DocumentEntity.builder()
                .storageKey(key).fileName("CV.pdf").type(DocumentType.PDF).size(1).folder(folder).build());
        return key;
    }

    @Test
    void deletesEverything_andOnlyTheUsersOwn() throws Exception {
        String mine = fill(token, user);
        String theirs = fill(otherToken, other);
        UserEntity withStripe = userRepository.findById(user.getId()).orElseThrow();
        withStripe.setStripeCustomerId("cus_dana");
        userRepository.save(withStripe);

        deleteAccount("Dana@Example.com ").andExpect(status().isNoContent());

        assertThat(userRepository.findById(user.getId())).isEmpty();
        assertThat(kanbanRepository.findAllByUserId(user.getId())).isEmpty();
        assertThat(folderRepository.findAllByUserIdOrderByCreatedAtAsc(user.getId())).isEmpty();
        assertThat(storage.objects).doesNotContainKey(mine).containsKey(theirs);
        verify(stripe).deleteCustomer("cus_dana");

        // The other account is untouched.
        assertThat(kanbanRepository.findAllByUserId(other.getId())).hasSize(1);
        assertThat(jobRepository.count()).isEqualTo(1);
        assertThat(documentRepository.count()).isEqualTo(1);

        // The old login no longer works.
        mockMvc.perform(get("/api/account").header("Authorization", "Bearer " + token))
                .andExpect(result -> assertThat(result.getResponse().getStatus()).isIn(401, 403));

        ArgumentCaptor<Email> sent = ArgumentCaptor.forClass(Email.class);
        verify(emailSender, atLeast(1)).send(sent.capture());
        assertThat(sent.getValue().to()).isEqualTo("dana@example.com");
        assertThat(sent.getValue().subject()).isEqualTo("Your Trackr account was deleted");
    }

    @Test
    void needsTheEmailTypedToConfirm() throws Exception {
        fill(token, user);
        deleteAccount("someone@example.com").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.confirm").value(AccountDeletionService.WRONG_CONFIRMATION));
        assertThat(userRepository.findById(user.getId())).isPresent();
        assertThat(kanbanRepository.findAllByUserId(user.getId())).hasSize(1);
    }

    @Test
    void whenStripeCantBeReached_nothingIsDeleted() throws Exception {
        UserEntity withStripe = userRepository.findById(user.getId()).orElseThrow();
        withStripe.setStripeCustomerId("cus_dana");
        userRepository.save(withStripe);
        doThrow(new StripeException("down", null, null, null)).when(stripe).deleteCustomer(anyString());

        deleteAccount("dana@example.com").andExpect(status().isBadGateway());
        assertThat(userRepository.findById(user.getId())).isPresent();
    }

    @Test
    void aCustomerStripeNoLongerKnows_doesntBlockIt() throws Exception {
        UserEntity withStripe = userRepository.findById(user.getId()).orElseThrow();
        withStripe.setStripeCustomerId("cus_test_mode");
        userRepository.save(withStripe);
        doThrow(new StripeException("No such customer", null, "resource_missing", "customer"))
                .when(stripe).deleteCustomer(anyString());

        deleteAccount("dana@example.com").andExpect(status().isNoContent());
        assertThat(userRepository.findById(user.getId())).isEmpty();
    }

    @Test
    void withoutAStripeCustomer_stripeIsntCalled() throws Exception {
        deleteAccount("dana@example.com").andExpect(status().isNoContent());
        verify(stripe, never()).deleteCustomer(anyString());
        assertThat(List.of(userRepository.findById(user.getId()))).allMatch(java.util.Optional::isEmpty);
    }
}
