package com.example.jobTracker.integrationTest;

import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.repositories.IDocumentContentRepository;
import com.example.jobTracker.repositories.IDocumentRepository;
import com.example.jobTracker.repositories.IFolderRepository;
import com.example.jobTracker.repositories.IJobRepository;
import com.example.jobTracker.repositories.IColumnRepository;
import com.example.jobTracker.repositories.IKanbanRepository;
import com.example.jobTracker.repositories.IUserRepository;
import com.example.jobTracker.services.DocumentService;
import com.example.jobTracker.services.JwtService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** /api/folder and /api/document: full Spring context, JWT security and H2. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class DocumentControllerTest {

    private static final byte[] PDF = "%PDF-1.7\n%test pdf\n".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] DOCX = {'P', 'K', 3, 4, 20, 0, 6, 0};

    @Autowired private MockMvc mockMvc;
    @Autowired private IDocumentContentRepository contentRepository;
    @Autowired private IDocumentRepository documentRepository;
    @Autowired private IFolderRepository folderRepository;
    @Autowired private IJobRepository jobRepository;
    @Autowired private IColumnRepository columnRepository;
    @Autowired private IKanbanRepository kanbanRepository;
    @Autowired private IUserRepository userRepository;
    @Autowired private JwtService jwtService;

    private String token;
    private String otherToken;

    @BeforeEach
    void setUp() {
        cleanUp();
        UserEntity user = userRepository.save(
                new UserEntity("Test", "test@gmail.com", "Password123@", new ArrayList<>()));
        UserEntity other = userRepository.save(
                new UserEntity("Other", "other@gmail.com", "Password123@", new ArrayList<>()));
        token = jwtService.generateToken(user);
        otherToken = jwtService.generateToken(other);
    }

    /** Other test classes delete all users, which folders reference: leave nothing behind. */
    @AfterEach
    void cleanUp() {
        contentRepository.deleteAll();
        documentRepository.deleteAll();
        folderRepository.deleteAll();
        jobRepository.deleteAll();
        columnRepository.deleteAll();
        kanbanRepository.deleteAll();
        userRepository.deleteAll();
    }

    private String createFolder(String name, String withToken) throws Exception {
        String body = mockMvc.perform(post("/api/folder/create")
                        .header("Authorization", "Bearer " + withToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.folderId");
    }

    private String upload(String folderId, String fileName, byte[] data) throws Exception {
        String body = mockMvc.perform(multipart("/api/document/upload")
                        .file(new MockMultipartFile("file", fileName, "application/octet-stream", data))
                        .param("folderId", folderId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.documentId");
    }

    // ---------- Folders ----------

    @Test
    void createFolder_trimsTheNameAndReturns201() throws Exception {
        mockMvc.perform(post("/api/folder/create")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"  Tech internships  \"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/api/folder/")))
                .andExpect(jsonPath("$.name").value("Tech internships"))
                .andExpect(jsonPath("$.documents").isEmpty());
    }

    @Test
    void createFolder_rejectsBlankAndLongNames() throws Exception {
        mockMvc.perform(post("/api/folder/create")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.name").value("Folder name cannot be blank"));

        mockMvc.perform(post("/api/folder/create")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + "a".repeat(51) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.name").value("Please make sure your folder name is at most 50 characters."));
    }

    @Test
    void getFolders_returnsOnlyTheUsersFoldersWithTheirDocuments() throws Exception {
        String tech = createFolder("Tech internships", token);
        createFolder("Design roles", token);
        createFolder("Someone else's", otherToken);
        upload(tech, "CV.pdf", PDF);

        mockMvc.perform(get("/api/folder").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].name").value("Tech internships"))
                .andExpect(jsonPath("$[0].documents[0].fileName").value("CV.pdf"))
                .andExpect(jsonPath("$[0].documents[0].type").value("PDF"))
                .andExpect(jsonPath("$[0].documents[0].size").value(PDF.length))
                .andExpect(jsonPath("$[1].name").value("Design roles"));
    }

    @Test
    void renameFolder_updatesTheName_andIs404ForSomeoneElse() throws Exception {
        String folder = createFolder("Tech", token);

        mockMvc.perform(patch("/api/folder/" + folder)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Tech internships\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Tech internships"));

        mockMvc.perform(patch("/api/folder/" + folder)
                        .header("Authorization", "Bearer " + otherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Mine now\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$['Not found']").value(DocumentService.FOLDER_NOT_FOUND));
    }

    @Test
    void deleteFolder_deletesItsDocumentsToo() throws Exception {
        String folder = createFolder("Tech", token);
        String keep = createFolder("Keep", token);
        upload(folder, "CV.pdf", PDF);
        upload(folder, "Letter.docx", DOCX);
        String kept = upload(keep, "Other.pdf", PDF);

        mockMvc.perform(delete("/api/folder/" + folder).header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/folder/" + folder).header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        assertEquals(1, folderRepository.count());
        assertEquals(1, documentRepository.count());
        assertEquals(1, contentRepository.count());
        assertTrue(contentRepository.existsById(java.util.UUID.fromString(kept)));
    }

    // ---------- Documents ----------

    @Test
    void upload_thenDownload_returnsTheSameBytesWithTheRightHeaders() throws Exception {
        String folder = createFolder("Tech", token);
        String pdf = upload(folder, "CV – Software Engineering.pdf", PDF);
        String docx = upload(folder, "C:\\Users\\me\\Letter.docx", DOCX);

        byte[] body = mockMvc.perform(get("/api/document/" + pdf + "/file").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf"))
                .andExpect(header().string("Content-Disposition", containsString("inline")))
                .andExpect(header().string("Content-Disposition", containsString("UTF-8''CV%20%E2%80%93%20Software%20Engineering.pdf")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andReturn().getResponse().getContentAsByteArray();
        assertArrayEquals(PDF, body);

        mockMvc.perform(get("/api/document/" + docx + "/file").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(content().contentType(
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                // The browser's folder path is dropped from the name.
                .andExpect(header().string("Content-Disposition", containsString("attachment")))
                .andExpect(header().string("Content-Disposition", containsString("Letter.docx")))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.not(containsString("Users"))));
    }

    @Test
    void download_isNotFoundForSomeoneElse() throws Exception {
        String folder = createFolder("Tech", token);
        String pdf = upload(folder, "CV.pdf", PDF);

        mockMvc.perform(get("/api/document/" + pdf + "/file").header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$['Not found']").value(DocumentService.DOCUMENT_NOT_FOUND));
    }

    @Test
    void upload_rejectsWrongTypesEmptyFilesAndSomeoneElsesFolder() throws Exception {
        String folder = createFolder("Tech", token);

        // A .pdf name with other content, and a type that isn't allowed at all.
        for (MockMultipartFile file : new MockMultipartFile[]{
                new MockMultipartFile("file", "CV.pdf", "application/pdf", "<html>hi</html>".getBytes()),
                new MockMultipartFile("file", "CV.txt", "text/plain", "hello".getBytes()),
                new MockMultipartFile("file", "Letter.docx", "application/octet-stream", PDF),
        }) {
            mockMvc.perform(multipart("/api/document/upload").file(file).param("folderId", folder)
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.file").value(DocumentService.FILE_WRONG_TYPE));
        }

        mockMvc.perform(multipart("/api/document/upload")
                        .file(new MockMultipartFile("file", "CV.pdf", "application/pdf", new byte[0]))
                        .param("folderId", folder)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.file").value(DocumentService.FILE_MISSING));

        mockMvc.perform(multipart("/api/document/upload")
                        .param("folderId", folder)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.file").value(DocumentService.FILE_MISSING));

        mockMvc.perform(multipart("/api/document/upload")
                        .file(new MockMultipartFile("file", "CV.pdf", "application/pdf", PDF))
                        .param("folderId", folder)
                        .header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$['Not found']").value(DocumentService.FOLDER_NOT_FOUND));

        assertEquals(0, documentRepository.count());
    }

    @Test
    void upload_rejectsFilesOver10Mb() throws Exception {
        String folder = createFolder("Tech", token);
        byte[] big = Arrays.copyOf(PDF, (int) DocumentService.MAX_FILE_SIZE + 1);

        mockMvc.perform(multipart("/api/document/upload")
                        .file(new MockMultipartFile("file", "Big.pdf", "application/pdf", big))
                        .param("folderId", folder)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.file").value(DocumentService.FILE_TOO_LARGE));
    }

    @Test
    void moveDocument_movesItToTheOtherFolder() throws Exception {
        String letters = createFolder("Personal letters", token);
        String cvs = createFolder("CVs", token);
        String cv = upload(letters, "CV.pdf", PDF);

        mockMvc.perform(patch("/api/document/" + cv + "/folder")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"folderId\":\"" + cvs + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documentId").value(cv))
                .andExpect(jsonPath("$.folderId").value(cvs));

        mockMvc.perform(get("/api/folder").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$[0].documents").isEmpty())
                .andExpect(jsonPath("$[1].documents[0].fileName").value("CV.pdf"));

        // The file itself moved along with it.
        byte[] body = mockMvc.perform(get("/api/document/" + cv + "/file").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertArrayEquals(PDF, body);
    }

    @Test
    void moveDocument_rejectsSomeoneElsesFolderOrDocument_andAMissingFolderId() throws Exception {
        String mine = createFolder("Mine", token);
        String theirs = createFolder("Theirs", otherToken);
        String cv = upload(mine, "CV.pdf", PDF);

        // Into someone else's folder: that folder is "not found", and the file stays put.
        mockMvc.perform(patch("/api/document/" + cv + "/folder")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"folderId\":\"" + theirs + "\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$['Not found']").value(DocumentService.FOLDER_NOT_FOUND));

        // Someone else moving my file into their folder.
        mockMvc.perform(patch("/api/document/" + cv + "/folder")
                        .header("Authorization", "Bearer " + otherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"folderId\":\"" + theirs + "\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$['Not found']").value(DocumentService.DOCUMENT_NOT_FOUND));

        mockMvc.perform(patch("/api/document/" + cv + "/folder")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.folderId").value("Folder id cannot be empty"));

        assertEquals(java.util.UUID.fromString(mine),
                documentRepository.findAll().getFirst().getFolder().getId());
    }

    @Test
    void deleteDocument_removesItAndItsBytes() throws Exception {
        String folder = createFolder("Tech", token);
        String pdf = upload(folder, "CV.pdf", PDF);

        mockMvc.perform(delete("/api/document/" + pdf).header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/document/" + pdf).header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        assertEquals(0, documentRepository.count());
        assertEquals(0, contentRepository.count());
        assertEquals(1, folderRepository.count());
    }

    @Test
    void endpointsNeedAToken() throws Exception {
        mockMvc.perform(get("/api/folder")).andExpect(status().isForbidden());
    }
}
