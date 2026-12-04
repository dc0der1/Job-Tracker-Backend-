package com.example.jobTracker.services;

import com.example.jobTracker.dtos.CompleteUploadRequest;
import com.example.jobTracker.dtos.FolderNameRequest;
import com.example.jobTracker.dtos.MoveDocumentRequest;
import com.example.jobTracker.dtos.SignedUrlResponse;
import com.example.jobTracker.dtos.StartUploadRequest;
import com.example.jobTracker.entities.DocumentEntity;
import com.example.jobTracker.entities.DocumentType;
import com.example.jobTracker.entities.FolderEntity;
import com.example.jobTracker.entities.Plan;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.exceptions.DocumentNotFoundException;
import com.example.jobTracker.exceptions.FolderNotFoundException;
import com.example.jobTracker.exceptions.InvalidDocumentException;
import com.example.jobTracker.exceptions.LimitReachedException;
import com.example.jobTracker.exceptions.LockedException;
import com.example.jobTracker.repositories.IDocumentRepository;
import com.example.jobTracker.repositories.IFolderRepository;
import com.example.jobTracker.storage.FileStorage;
import com.example.jobTracker.storage.StoredFilesDeleted;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.ContentDisposition;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.HashSet;
import java.util.Collection;
import java.util.Locale;
import java.util.UUID;

/**
 * Folders of documents (CVs, personal letters) and the files in them. Every
 * operation is scoped to the authenticated user: someone else's folder or
 * document is reported as "not found" so its existence isn't revealed.
 *
 * <p>Files go straight between the browser and file storage (R2):
 * <ol>
 *   <li>{@link #startUpload} checks the name, size and folder and returns a
 *       signed URL for "pending/USER/ID".</li>
 *   <li>The browser PUTs the file there.</li>
 *   <li>{@link #completeUpload} checks what arrived (size, and the first bytes
 *       for the type), moves it to "documents/USER/ID" and saves the record.</li>
 * </ol>
 * Uploads that are never completed stay under "pending/", which a lifecycle
 * rule on the bucket clears out after a day.
 */
@Service
@RequiredArgsConstructor
public class DocumentService {

    public static final String FOLDER_NOT_FOUND = "No folder found with this id";
    public static final String DOCUMENT_NOT_FOUND = "No document found with this id";

    public static final long MAX_FILE_SIZE = 10L * 1024 * 1024;
    public static final int MAX_FILE_NAME_LENGTH = 255;

    public static final String FILE_MISSING = "Please choose a file to upload.";
    public static final String FILE_TOO_LARGE = "Please make sure the file is at most 10 MB.";
    public static final String FILE_WRONG_TYPE = "Only PDF and DOCX files can be uploaded.";
    public static final String FILE_NAME_TOO_LONG = "Please make sure the file name is at most 255 characters.";
    // Per-account limits depend on the plan: see Plan.

    public static String fileLimitReached(Plan plan) {
        return "You’ve reached the limit of " + plan.getMaxFiles() + " files. Delete some to upload more."
                + plan.upgradeHint("up to " + Plan.PREMIUM.getMaxFiles());
    }

    public static String storageFull(Plan plan) {
        return "This file would take you over your " + plan.storageLabel()
                + " of storage. Delete some files to make room."
                + plan.upgradeHint(Plan.PREMIUM.storageLabel());
    }

    public static String folderLimitReached(Plan plan) {
        return "You can have up to " + plan.getMaxFolders() + " folders. Delete one to create another."
                + plan.upgradeHint("up to " + Plan.PREMIUM.getMaxFolders());
    }

    public static final String UPLOAD_NOT_FOUND = "The file didn’t finish uploading. Please try again.";
    public static final String ALREADY_UPLOADED = "This file has already been saved.";

    private static final byte[] PDF_SIGNATURE = {'%', 'P', 'D', 'F', '-'};
    /** DOCX files are ZIP archives. */
    private static final byte[] ZIP_SIGNATURE = {'P', 'K', 3, 4};
    private static final int SIGNATURE_LENGTH = PDF_SIGNATURE.length;

    private final IFolderRepository folderRepository;
    private final IDocumentRepository documentRepository;
    private final FileStorage storage;
    private final ApplicationEventPublisher events;

    // ---------- Folders ----------

    @Transactional(readOnly = true)
    public List<FolderEntity> getFolders(UserEntity user) {
        return folderRepository.findAllByUserIdOrderByCreatedAtAsc(user.getId());
    }

    @Transactional
    public FolderEntity createFolder(FolderNameRequest request, UserEntity user) {
        Plan plan = user.currentPlan();
        if (folderRepository.countByUserIdAndLockedFalse(user.getId()) >= plan.getMaxFolders()) {
            throw new LimitReachedException("name", folderLimitReached(plan));
        }
        FolderEntity folder = FolderEntity.builder()
                .name(request.getName().trim())
                .user(user)
                .build();
        return folderRepository.save(folder);
    }

    @Transactional
    public FolderEntity renameFolder(UUID folderId, FolderNameRequest request, UserEntity user) {
        FolderEntity folder = findUsableFolder(folderId, user);
        folder.setName(request.getName().trim());
        return folderRepository.save(folder);
    }

    /** Deletes the folder and every document in it. */
    @Transactional
    public void deleteFolder(UUID folderId, UserEntity user) {
        FolderEntity folder = findOwnedFolder(folderId, user);
        List<String> files = documentRepository.findStorageKeysInFolder(folder.getId());
        documentRepository.deleteAllInFolder(folder.getId());
        folderRepository.deleteFolderById(folder.getId());
        events.publishEvent(new StoredFilesDeleted(files));
    }

    // ---------- Documents ----------

    /** Checks the file before it's sent, and returns where the browser should upload it. */
    @Transactional(readOnly = true)
    public SignedUrlResponse startUpload(StartUploadRequest request, UserEntity user) {
        findUsableFolder(request.getFolderId(), user);
        String fileName = validFileName(request.getFileName());
        if (request.getSize() <= 0) throw new InvalidDocumentException(FILE_MISSING);
        if (request.getSize() > MAX_FILE_SIZE) throw new InvalidDocumentException(FILE_TOO_LARGE);
        DocumentType type = typeFromName(fileName);
        checkRoomFor(request.getSize(), user);

        UUID documentId = UUID.randomUUID();
        FileStorage.SignedUrl upload = storage.signUpload(
                pendingKey(user, documentId), type.getContentType(), request.getSize());
        return new SignedUrlResponse(documentId, upload.url(), upload.headers(), upload.expiresAt());
    }

    /** Saves a file the browser has uploaded, after checking what actually arrived. */
    @Transactional
    public DocumentEntity completeUpload(CompleteUploadRequest request, UserEntity user) {
        FolderEntity folder = findUsableFolder(request.getFolderId(), user);
        String fileName = validFileName(request.getFileName());
        DocumentType type = typeFromName(fileName);
        UUID documentId = request.getDocumentId();
        if (documentRepository.existsById(documentId)) throw new InvalidDocumentException(ALREADY_UPLOADED);

        // The key includes the user's id, so nobody can claim someone else's upload.
        String pending = pendingKey(user, documentId);
        long size = storage.size(pending).orElseThrow(() -> new InvalidDocumentException(UPLOAD_NOT_FOUND));
        String problem = size == 0 ? FILE_MISSING
                : size > MAX_FILE_SIZE ? FILE_TOO_LARGE
                : !hasSignature(type, storage.readStart(pending, SIGNATURE_LENGTH)) ? FILE_WRONG_TYPE
                : null;
        if (problem != null) {
            storage.delete(List.of(pending));
            throw new InvalidDocumentException(problem);
        }
        // Again with the real size: other uploads may have finished meanwhile.
        try {
            checkRoomFor(size, user);
        } catch (LimitReachedException e) {
            storage.delete(List.of(pending));
            throw e;
        }

        String key = "documents/" + user.getId() + "/" + documentId;
        DocumentEntity document = documentRepository.saveAndFlush(DocumentEntity.builder()
                .id(documentId)
                .storageKey(key)
                .fileName(fileName)
                .type(type)
                .size(size)
                .folder(folder)
                .build());
        // Last, so a failure here rolls the record back too.
        storage.move(pending, key);
        return document;
    }

    /**
     * A short-lived link to the file. PDFs open in the browser ("inline");
     * DOCX files download, since browsers can't show them.
     */
    @Transactional(readOnly = true)
    public SignedUrlResponse getDownloadUrl(UUID documentId, UserEntity user) {
        DocumentEntity document = findOwnedDocument(documentId, user); // locked files too: the owner can always take a copy
        String disposition = (document.getType() == DocumentType.PDF
                ? ContentDisposition.inline()
                : ContentDisposition.attachment())
                .filename(document.getFileName(), StandardCharsets.UTF_8)
                .build()
                .toString();
        FileStorage.SignedUrl download = storage.signDownload(
                document.getStorageKey(), document.getType().getContentType(), disposition);
        return new SignedUrlResponse(document.getId(), download.url(), download.headers(), download.expiresAt());
    }

    /** Moves a document to another of the user's folders (its file stays where it is). */
    @Transactional
    public DocumentEntity moveDocument(UUID documentId, MoveDocumentRequest request, UserEntity user) {
        DocumentEntity document = findUsableDocument(documentId, user);
        FolderEntity target = findUsableFolder(request.getFolderId(), user);
        document.setFolder(target);
        return documentRepository.save(document);
    }

    @Transactional
    public void deleteDocument(UUID documentId, UserEntity user) {
        DocumentEntity document = findOwnedDocument(documentId, user);
        documentRepository.delete(document);
        events.publishEvent(new StoredFilesDeleted(List.of(document.getStorageKey())));
    }

    // ---------- Helpers ----------

    /** The name without any folder path some browsers include, trimmed. */
    static String cleanFileName(String original) {
        if (original == null) return "";
        String name = original.substring(Math.max(original.lastIndexOf('/'), original.lastIndexOf('\\')) + 1);
        return name.replaceAll("\\p{Cntrl}", "").trim();
    }

    /** Throws unless the user can store one more file of this size. */
    private void checkRoomFor(long size, UserEntity user) {
        Plan plan = user.currentPlan();
        if (documentRepository.countByFolderUserIdAndLockedFalse(user.getId()) >= plan.getMaxFiles()) {
            throw new LimitReachedException("file", fileLimitReached(plan));
        }
        if (documentRepository.sumUnlockedSizeByUserId(user.getId()) + size > plan.getMaxStorage()) {
            throw new LimitReachedException("file", storageFull(plan));
        }
    }

    private static String pendingKey(UserEntity user, UUID documentId) {
        return "pending/" + user.getId() + "/" + documentId;
    }

    private static String validFileName(String original) {
        String fileName = cleanFileName(original);
        if (fileName.isEmpty()) throw new InvalidDocumentException(FILE_MISSING);
        if (fileName.length() > MAX_FILE_NAME_LENGTH) throw new InvalidDocumentException(FILE_NAME_TOO_LONG);
        return fileName;
    }

    /** The file's type from its extension. */
    static DocumentType typeFromName(String fileName) {
        String lower = fileName.toLowerCase(Locale.ROOT);
        for (DocumentType type : DocumentType.values()) {
            if (lower.endsWith(type.getExtension())) return type;
        }
        throw new InvalidDocumentException(FILE_WRONG_TYPE);
    }

    /**
     * Whether the file's first bytes match its type, so a renamed file of
     * another kind is rejected.
     */
    static boolean hasSignature(DocumentType type, byte[] start) {
        byte[] signature = type == DocumentType.PDF ? PDF_SIGNATURE : ZIP_SIGNATURE;
        return start.length >= signature.length
                && Arrays.equals(start, 0, signature.length, signature, 0, signature.length);
    }

    private FolderEntity findOwnedFolder(UUID folderId, UserEntity user) {
        return folderRepository.findByIdAndUserId(folderId, user.getId())
                .orElseThrow(() -> new FolderNotFoundException(FOLDER_NOT_FOUND));
    }

    public static final String SOME_FOLDERS_NOT_FOUND = "Some of the folders weren’t found. Nothing was deleted.";
    public static final String SOME_FILES_NOT_FOUND = "Some of the files weren’t found. Nothing was deleted.";

    /**
     * Deletes several folders at once, with their files (from storage too, once
     * committed). Locked ones too. All or nothing: if any isn't the user's, none go.
     */
    @Transactional
    public void deleteFolders(Collection<UUID> folderIds, UserEntity user) {
        Set<UUID> ids = new HashSet<>(folderIds);
        if (folderRepository.findOwnedIds(ids, user.getId()).size() != ids.size()) {
            throw new FolderNotFoundException(SOME_FOLDERS_NOT_FOUND);
        }
        List<String> files = documentRepository.findStorageKeysInFolders(ids);
        documentRepository.deleteAllInFolders(ids);
        folderRepository.deleteFoldersByIds(ids);
        events.publishEvent(new StoredFilesDeleted(files));
    }

    /** Deletes several files at once (from storage too, once committed). All or nothing. */
    @Transactional
    public void deleteDocuments(Collection<UUID> documentIds, UserEntity user) {
        Set<UUID> ids = new HashSet<>(documentIds);
        List<Object[]> owned = documentRepository.findOwnedKeys(ids, user.getId());
        if (owned.size() != ids.size()) throw new DocumentNotFoundException(SOME_FILES_NOT_FOUND);
        documentRepository.deleteDocumentsByIds(ids);
        events.publishEvent(new StoredFilesDeleted(owned.stream().map(row -> (String) row[1]).toList()));
    }

    /** Like {@link #findOwnedFolder}, but refuses a folder locked by the free plan. */
    private FolderEntity findUsableFolder(UUID folderId, UserEntity user) {
        FolderEntity folder = findOwnedFolder(folderId, user);
        if (folder.isLocked()) throw new LockedException(LockedException.FOLDER);
        return folder;
    }

    /** Like {@link #findOwnedDocument}, but refuses a file locked by the free plan. */
    private DocumentEntity findUsableDocument(UUID documentId, UserEntity user) {
        DocumentEntity document = findOwnedDocument(documentId, user);
        if (document.isLocked()) throw new LockedException(LockedException.FILE);
        return document;
    }

    private DocumentEntity findOwnedDocument(UUID documentId, UserEntity user) {
        return documentRepository.findByIdAndFolderUserId(documentId, user.getId())
                .orElseThrow(() -> new DocumentNotFoundException(DOCUMENT_NOT_FOUND));
    }
}
