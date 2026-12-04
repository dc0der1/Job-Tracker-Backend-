package com.example.jobTracker.integrationTest;

import com.example.jobTracker.entities.Plan;
import com.example.jobTracker.entities.UserEntity;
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
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** /api/folder and /api/document: full Spring context, JWT security, H2 and in-memory file storage. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(FakeFileStorage.Config.class)
public class DocumentControllerTest {

    private static final byte[] PDF = "%PDF-1.7\n%test pdf\n".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] DOCX = {'P', 'K', 3, 4, 20, 0, 6, 0};

    @Autowired private MockMvc mockMvc;
    @Autowired private FakeFileStorage storage;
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
        storage.objects.clear();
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

    private String json(Object... keysAndValues) {
        StringBuilder body = new StringBuilder("{");
        for (int i = 0; i < keysAndValues.length; i += 2) {
            if (i > 0) body.append(',');
            Object value = keysAndValues[i + 1];
            body.append('"').append(keysAndValues[i]).append("\":")
                    .append(value instanceof Number ? value.toString()
                            : "\"" + value.toString().replace("\\", "\\\\").replace("\"", "\\\"") + "\"");
        }
        return body.append('}').toString();
    }

    /** Step 1: the upload URL response. */
    private org.springframework.test.web.servlet.ResultActions startUpload(
            String folderId, String fileName, long size, String withToken) throws Exception {
        return mockMvc.perform(post("/api/document/upload-url")
                .header("Authorization", "Bearer " + withToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json("folderId", folderId, "fileName", fileName, "size", size)));
    }

    /** Step 3: saving the uploaded file. */
    private org.springframework.test.web.servlet.ResultActions complete(
            String documentId, String folderId, String fileName, String withToken) throws Exception {
        return mockMvc.perform(post("/api/document/complete")
                .header("Authorization", "Bearer " + withToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json("documentId", documentId, "folderId", folderId, "fileName", fileName)));
    }

    /** The whole upload, as the browser does it. Returns the document id. */
    private String upload(String folderId, String fileName, byte[] data) throws Exception {
        String ticket = startUpload(folderId, fileName, data.length, token)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String documentId = JsonPath.read(ticket, "$.documentId");
        storage.put(URI.create(JsonPath.read(ticket, "$.url")), data);
        complete(documentId, folderId, fileName, token).andExpect(status().isCreated());
        return documentId;
    }

    private String storageKey(String documentId) {
        return documentRepository.findById(UUID.fromString(documentId)).orElseThrow().getStorageKey();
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
        // Only the kept file is left in storage.
        assertEquals(java.util.Set.of(storageKey(kept)), storage.objects.keySet());
    }

    // ---------- Documents ----------

    @Test
    void upload_givesASignedUrlUnderPending_thenSavesTheFileUnderDocuments() throws Exception {
        String folder = createFolder("Tech", token);

        String ticket = startUpload(folder, "CV.pdf", PDF.length, token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.headers['content-type']").value("application/pdf"))
                .andExpect(jsonPath("$.expiresAt").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        String documentId = JsonPath.read(ticket, "$.documentId");
        URI url = URI.create(JsonPath.read(ticket, "$.url"));
        assertTrue(url.getPath().contains("/pending/"), url.toString());
        // Nothing is saved until the upload is completed.
        assertEquals(0, documentRepository.count());

        storage.put(url, PDF);
        complete(documentId, folder, "CV.pdf", token)
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/api/document/" + documentId)))
                .andExpect(jsonPath("$.documentId").value(documentId))
                .andExpect(jsonPath("$.folderId").value(folder))
                .andExpect(jsonPath("$.fileName").value("CV.pdf"))
                .andExpect(jsonPath("$.type").value("PDF"))
                .andExpect(jsonPath("$.size").value(PDF.length));

        String key = storageKey(documentId);
        assertTrue(key.startsWith("documents/") && key.endsWith(documentId), key);
        assertEquals(java.util.Set.of(key), storage.objects.keySet());
        assertArrayEquals(PDF, storage.objects.get(key));

        // Completing it twice doesn't make a second copy.
        complete(documentId, folder, "CV.pdf", token)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.file").value(DocumentService.ALREADY_UPLOADED));
        assertEquals(1, documentRepository.count());
    }

    @Test
    void downloadUrl_opensPdfsInline_andDownloadsDocx() throws Exception {
        String folder = createFolder("Tech", token);
        String pdf = upload(folder, "CV – Software Engineering.pdf", PDF);
        String docx = upload(folder, "C:\\Users\\me\\Letter.docx", DOCX);

        String pdfUrl = mockMvc.perform(get("/api/document/" + pdf + "/download-url")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andReturn().getResponse().getContentAsString();
        String url = JsonPath.read(pdfUrl, "$.url");
        assertTrue(url.contains(storageKey(pdf)), url);
        assertTrue(url.contains("response-content-type=application/pdf"), url);
        assertTrue(url.contains("inline"), url);
        // The UTF-8 file name survives (encoded twice: once in the header value, once in the URL).
        assertTrue(url.contains("CV%2520%25E2%2580%2593%2520Software%2520Engineering.pdf"), url);

        String docxUrl = JsonPath.read(mockMvc.perform(get("/api/document/" + docx + "/download-url")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), "$.url");
        assertTrue(docxUrl.contains("attachment"), docxUrl);
        assertTrue(docxUrl.contains("wordprocessingml"), docxUrl);
        // The browser's folder path is dropped from the name.
        assertTrue(docxUrl.contains("Letter.docx") && !docxUrl.contains("Users"), docxUrl);
    }

    @Test
    void downloadUrl_isNotFoundForSomeoneElse() throws Exception {
        String folder = createFolder("Tech", token);
        String pdf = upload(folder, "CV.pdf", PDF);

        mockMvc.perform(get("/api/document/" + pdf + "/download-url").header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$['Not found']").value(DocumentService.DOCUMENT_NOT_FOUND));
    }

    @Test
    void startUpload_rejectsBadNamesSizesAndSomeoneElsesFolder() throws Exception {
        String folder = createFolder("Tech", token);

        startUpload(folder, "CV.txt", 10, token)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.file").value(DocumentService.FILE_WRONG_TYPE));
        startUpload(folder, "CV.pdf", 0, token)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.file").value(DocumentService.FILE_MISSING));
        startUpload(folder, "  ", 10, token)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.file").value(DocumentService.FILE_MISSING));
        startUpload(folder, "a".repeat(252) + ".pdf", 10, token)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.file").value(DocumentService.FILE_NAME_TOO_LONG));
        startUpload(folder, "Big.pdf", DocumentService.MAX_FILE_SIZE + 1, token)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.file").value(DocumentService.FILE_TOO_LARGE));
        startUpload(folder, "CV.pdf", 10, otherToken)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$['Not found']").value(DocumentService.FOLDER_NOT_FOUND));
        mockMvc.perform(post("/api/document/upload-url")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("fileName", "CV.pdf", "size", 10)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.folderId").value("Folder id cannot be empty"));
    }

    @Test
    void complete_checksWhatWasActuallyUploaded_andDeletesItIfItsWrong() throws Exception {
        String folder = createFolder("Tech", token);

        // A .pdf name with other content, and a PDF named .docx.
        record Case(String name, byte[] data) {}
        for (Case c : new Case[]{
                new Case("CV.pdf", "<html>hi</html>".getBytes(StandardCharsets.US_ASCII)),
                new Case("Letter.docx", PDF),
        }) {
            String ticket = startUpload(folder, c.name(), c.data().length, token)
                    .andReturn().getResponse().getContentAsString();
            storage.put(URI.create(JsonPath.read(ticket, "$.url")), c.data());
            complete(JsonPath.read(ticket, "$.documentId"), folder, c.name(), token)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.file").value(DocumentService.FILE_WRONG_TYPE));
        }

        // Bigger than allowed (the size was lied about when starting).
        String ticket = startUpload(folder, "Big.pdf", 10, token).andReturn().getResponse().getContentAsString();
        storage.put(URI.create(JsonPath.read(ticket, "$.url")), Arrays.copyOf(PDF, (int) DocumentService.MAX_FILE_SIZE + 1));
        complete(JsonPath.read(ticket, "$.documentId"), folder, "Big.pdf", token)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.file").value(DocumentService.FILE_TOO_LARGE));

        // Never uploaded.
        complete(UUID.randomUUID().toString(), folder, "CV.pdf", token)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.file").value(DocumentService.UPLOAD_NOT_FOUND));

        assertEquals(0, documentRepository.count());
        assertTrue(storage.objects.isEmpty(), storage.objects.keySet().toString());
    }

    @Test
    void complete_cantClaimSomeoneElsesUpload() throws Exception {
        String mine = createFolder("Mine", token);
        String theirs = createFolder("Theirs", otherToken);

        String ticket = startUpload(mine, "CV.pdf", PDF.length, token).andReturn().getResponse().getContentAsString();
        String documentId = JsonPath.read(ticket, "$.documentId");
        storage.put(URI.create(JsonPath.read(ticket, "$.url")), PDF);

        // The other user can't save my upload into their folder (it's not under their id)...
        complete(documentId, theirs, "CV.pdf", otherToken)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.file").value(DocumentService.UPLOAD_NOT_FOUND));
        // ...nor into mine.
        complete(documentId, mine, "CV.pdf", otherToken)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$['Not found']").value(DocumentService.FOLDER_NOT_FOUND));
        assertEquals(0, documentRepository.count());

        complete(documentId, mine, "CV.pdf", token).andExpect(status().isCreated());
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

        // Its file stays where it is, and still opens.
        assertArrayEquals(PDF, storage.objects.get(storageKey(cv)));
        mockMvc.perform(get("/api/document/" + cv + "/download-url").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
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
    void deleteDocument_removesItAndItsFile() throws Exception {
        String folder = createFolder("Tech", token);
        String pdf = upload(folder, "CV.pdf", PDF);
        String key = storageKey(pdf);

        mockMvc.perform(delete("/api/document/" + pdf).header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/document/" + pdf).header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        assertEquals(0, documentRepository.count());
        assertFalse(storage.objects.containsKey(key));
        assertEquals(1, folderRepository.count());
    }

    // ---------- Per-account limits ----------

    /** Records a stored file directly, as if uploaded earlier. */
    private void storedFile(String folderId, long size) {
        documentRepository.save(com.example.jobTracker.entities.DocumentEntity.builder()
                .storageKey("documents/test/" + UUID.randomUUID())
                .fileName("Old.pdf")
                .type(com.example.jobTracker.entities.DocumentType.PDF)
                .size(size)
                .folder(folderRepository.findById(UUID.fromString(folderId)).orElseThrow())
                .build());
    }

    @Test
    void uploads_stopAtTheFileLimit() throws Exception {
        String folder = createFolder("Tech", token);
        for (int i = 0; i < Plan.FREE.getMaxFiles(); i++) storedFile(folder, 10);

        startUpload(folder, "CV.pdf", PDF.length, token)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.file").value(DocumentService.fileLimitReached(Plan.FREE)));
        // Someone else isn't affected.
        startUpload(createFolder("Theirs", otherToken), "CV.pdf", PDF.length, otherToken).andExpect(status().isOk());
    }

    @Test
    void uploads_stopAtTheStorageLimit_evenIfItFillsUpDuringTheUpload() throws Exception {
        String folder = createFolder("Tech", token);
        storedFile(folder, Plan.FREE.getMaxStorage() - 5 * 1024 * 1024);

        startUpload(folder, "Big.pdf", 6 * 1024 * 1024, token)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.file").value(DocumentService.storageFull(Plan.FREE)));

        // Fits when it starts; another file fills the space before it's completed.
        String ticket = startUpload(folder, "CV.pdf", PDF.length, token)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        storage.put(URI.create(JsonPath.read(ticket, "$.url")), PDF);
        storedFile(folder, 5 * 1024 * 1024);
        complete(JsonPath.read(ticket, "$.documentId"), folder, "CV.pdf", token)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.file").value(DocumentService.storageFull(Plan.FREE)));
        assertTrue(storage.objects.isEmpty(), "the refused upload is removed from storage");
    }

    @Test
    void folders_stopAtTheLimit() throws Exception {
        for (int i = 0; i < Plan.FREE.getMaxFolders(); i++) createFolder("Folder " + i, token);

        mockMvc.perform(post("/api/folder/create")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"One more\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.name").value(DocumentService.folderLimitReached(Plan.FREE)));
    }

    @Test
    void limitMessagesOnTheFreePlanMentionPremium() {
        assertEquals("You’ve reached the limit of 20 files. Delete some to upload more. Premium allows up to 500.",
                DocumentService.fileLimitReached(Plan.FREE));
        assertEquals("This file would take you over your 50 MB of storage. Delete some files to make room. Premium allows 1 GB.",
                DocumentService.storageFull(Plan.FREE));
        assertEquals("You’ve reached the limit of 500 files. Delete some to upload more.",
                DocumentService.fileLimitReached(Plan.PREMIUM));
    }

    @Test
    void premium_raisesTheLimits_untilItRunsOut() throws Exception {
        String folder = createFolder("Tech", token);
        for (int i = 0; i < Plan.FREE.getMaxFiles(); i++) storedFile(folder, 10);
        startUpload(folder, "CV.pdf", PDF.length, token).andExpect(status().isBadRequest());

        setPremiumUntil("test@gmail.com", Instant.now().plus(Duration.ofDays(30)));
        startUpload(folder, "CV.pdf", PDF.length, token).andExpect(status().isOk());

        setPremiumUntil("test@gmail.com", Instant.now().minus(Duration.ofMinutes(1)));
        startUpload(folder, "CV.pdf", PDF.length, token)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.file").value(DocumentService.fileLimitReached(Plan.FREE)));
    }

    private void setPremiumUntil(String email, Instant until) {
        UserEntity user = userRepository.findByEmail(email).orElseThrow();
        user.setPremiumUntil(until);
        userRepository.save(user);
    }

    @Test
    void endpointsNeedAToken() throws Exception {
        mockMvc.perform(get("/api/folder")).andExpect(status().isForbidden());
    }
}
