package com.example.jobTracker.services;

import com.example.jobTracker.dtos.FolderNameRequest;
import com.example.jobTracker.dtos.MoveDocumentRequest;
import com.example.jobTracker.entities.DocumentContentEntity;
import com.example.jobTracker.entities.DocumentEntity;
import com.example.jobTracker.entities.DocumentType;
import com.example.jobTracker.entities.FolderEntity;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.exceptions.DocumentNotFoundException;
import com.example.jobTracker.exceptions.FolderNotFoundException;
import com.example.jobTracker.exceptions.InvalidDocumentException;
import com.example.jobTracker.repositories.IDocumentContentRepository;
import com.example.jobTracker.repositories.IDocumentRepository;
import com.example.jobTracker.repositories.IFolderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Folders of documents (CVs, personal letters) and the files in them. Every
 * operation is scoped to the authenticated user: someone else's folder or
 * document is reported as "not found" so its existence isn't revealed.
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

    private static final byte[] PDF_SIGNATURE = {'%', 'P', 'D', 'F', '-'};
    /** DOCX files are ZIP archives. */
    private static final byte[] ZIP_SIGNATURE = {'P', 'K', 3, 4};

    private final IFolderRepository folderRepository;
    private final IDocumentRepository documentRepository;
    private final IDocumentContentRepository contentRepository;

    /** The bytes of a document, with its details for the download headers. */
    public record DocumentFile(DocumentEntity document, byte[] data) {}

    // ---------- Folders ----------

    @Transactional(readOnly = true)
    public List<FolderEntity> getFolders(UserEntity user) {
        return folderRepository.findAllByUserIdOrderByCreatedAtAsc(user.getId());
    }

    @Transactional
    public FolderEntity createFolder(FolderNameRequest request, UserEntity user) {
        FolderEntity folder = FolderEntity.builder()
                .name(request.getName().trim())
                .user(user)
                .build();
        return folderRepository.save(folder);
    }

    @Transactional
    public FolderEntity renameFolder(UUID folderId, FolderNameRequest request, UserEntity user) {
        FolderEntity folder = findOwnedFolder(folderId, user);
        folder.setName(request.getName().trim());
        return folderRepository.save(folder);
    }

    /** Deletes the folder and every document in it. */
    @Transactional
    public void deleteFolder(UUID folderId, UserEntity user) {
        FolderEntity folder = findOwnedFolder(folderId, user);
        // Bulk deletes, so the files' bytes are never loaded just to delete them.
        contentRepository.deleteAllInFolder(folder.getId());
        documentRepository.deleteAllInFolder(folder.getId());
        folderRepository.deleteFolderById(folder.getId());
    }

    // ---------- Documents ----------

    @Transactional
    public DocumentEntity uploadDocument(UUID folderId, MultipartFile file, UserEntity user) {
        FolderEntity folder = findOwnedFolder(folderId, user);

        if (file == null || file.isEmpty()) throw new InvalidDocumentException(FILE_MISSING);
        if (file.getSize() > MAX_FILE_SIZE) throw new InvalidDocumentException(FILE_TOO_LARGE);

        String fileName = cleanFileName(file.getOriginalFilename());
        if (fileName.isEmpty()) throw new InvalidDocumentException(FILE_MISSING);
        if (fileName.length() > MAX_FILE_NAME_LENGTH) throw new InvalidDocumentException(FILE_NAME_TOO_LONG);

        byte[] data = readBytes(file);
        DocumentType type = detectType(fileName, data);

        // Ids are assigned up front, so save() merges and returns a copy: link the copy.
        DocumentEntity document = documentRepository.save(DocumentEntity.builder()
                .fileName(fileName)
                .type(type)
                .size(data.length)
                .folder(folder)
                .build());
        contentRepository.save(new DocumentContentEntity(document, data));
        return document;
    }

    @Transactional(readOnly = true)
    public DocumentFile getDocumentFile(UUID documentId, UserEntity user) {
        DocumentEntity document = findOwnedDocument(documentId, user);
        DocumentContentEntity content = contentRepository.findById(document.getId())
                .orElseThrow(() -> new DocumentNotFoundException(DOCUMENT_NOT_FOUND));
        return new DocumentFile(document, content.getData());
    }

    /** Moves a document to another of the user's folders (its bytes stay where they are). */
    @Transactional
    public DocumentEntity moveDocument(UUID documentId, MoveDocumentRequest request, UserEntity user) {
        DocumentEntity document = findOwnedDocument(documentId, user);
        FolderEntity target = findOwnedFolder(request.getFolderId(), user);
        document.setFolder(target);
        return documentRepository.save(document);
    }

    @Transactional
    public void deleteDocument(UUID documentId, UserEntity user) {
        DocumentEntity document = findOwnedDocument(documentId, user);
        contentRepository.deleteById(document.getId());
        documentRepository.delete(document);
    }

    // ---------- Helpers ----------

    /** The name without any folder path some browsers include, trimmed. */
    static String cleanFileName(String original) {
        if (original == null) return "";
        String name = original.substring(Math.max(original.lastIndexOf('/'), original.lastIndexOf('\\')) + 1);
        return name.replaceAll("\\p{Cntrl}", "").trim();
    }

    /**
     * The file's type from its extension, checked against its first bytes so a
     * renamed file of another kind is rejected.
     */
    static DocumentType detectType(String fileName, byte[] data) {
        String lower = fileName.toLowerCase(Locale.ROOT);
        if (lower.endsWith(DocumentType.PDF.getExtension()) && startsWith(data, PDF_SIGNATURE)) {
            return DocumentType.PDF;
        }
        if (lower.endsWith(DocumentType.DOCX.getExtension()) && startsWith(data, ZIP_SIGNATURE)) {
            return DocumentType.DOCX;
        }
        throw new InvalidDocumentException(FILE_WRONG_TYPE);
    }

    private static boolean startsWith(byte[] data, byte[] prefix) {
        return data.length >= prefix.length && Arrays.equals(data, 0, prefix.length, prefix, 0, prefix.length);
    }

    private static byte[] readBytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private FolderEntity findOwnedFolder(UUID folderId, UserEntity user) {
        return folderRepository.findByIdAndUserId(folderId, user.getId())
                .orElseThrow(() -> new FolderNotFoundException(FOLDER_NOT_FOUND));
    }

    private DocumentEntity findOwnedDocument(UUID documentId, UserEntity user) {
        return documentRepository.findByIdAndFolderUserId(documentId, user.getId())
                .orElseThrow(() -> new DocumentNotFoundException(DOCUMENT_NOT_FOUND));
    }
}
