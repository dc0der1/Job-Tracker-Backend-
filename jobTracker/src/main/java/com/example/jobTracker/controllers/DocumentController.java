package com.example.jobTracker.controllers;

import com.example.jobTracker.dtos.DocumentResponse;
import com.example.jobTracker.dtos.MoveDocumentRequest;
import com.example.jobTracker.entities.DocumentEntity;
import com.example.jobTracker.entities.DocumentType;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.services.DocumentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

@RestController
@RequestMapping("/api/document")
@RequiredArgsConstructor
public class DocumentController {

    private final DocumentService documentService;

    /** Multipart form with "folderId" and "file" (a PDF or DOCX of at most 10 MB). */
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> uploadDocument(
            @RequestParam UUID folderId,
            @RequestParam MultipartFile file,
            @AuthenticationPrincipal UserEntity user
    ) {
        DocumentEntity document = documentService.uploadDocument(folderId, file, user);
        return ResponseEntity.created(URI.create("/api/document/" + document.getId() + "/file"))
                .body(DocumentResponse.fromModel(document));
    }

    /**
     * The file itself. PDFs are sent "inline" so a browser can show them;
     * DOCX files as an attachment, since browsers can't.
     */
    @GetMapping("/{documentId}/file")
    public ResponseEntity<byte[]> getDocumentFile(
            @PathVariable UUID documentId,
            @AuthenticationPrincipal UserEntity user
    ) {
        DocumentService.DocumentFile file = documentService.getDocumentFile(documentId, user);
        DocumentEntity document = file.document();

        ContentDisposition disposition = (document.getType() == DocumentType.PDF
                ? ContentDisposition.inline()
                : ContentDisposition.attachment())
                .filename(document.getFileName(), StandardCharsets.UTF_8)
                .build();

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(document.getType().getContentType()))
                .contentLength(file.data().length)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.noStore().cachePrivate())
                .body(file.data());
    }

    /** Moves the document to another of the user's folders; returns it with its new folderId. */
    @PatchMapping("/{documentId}/folder")
    public ResponseEntity<?> moveDocument(
            @PathVariable UUID documentId,
            @RequestBody @Valid MoveDocumentRequest request,
            @AuthenticationPrincipal UserEntity user
    ) {
        return ResponseEntity.ok(DocumentResponse.fromModel(documentService.moveDocument(documentId, request, user)));
    }

    @DeleteMapping("/{documentId}")
    public ResponseEntity<?> deleteDocument(
            @PathVariable UUID documentId,
            @AuthenticationPrincipal UserEntity user
    ) {
        documentService.deleteDocument(documentId, user);
        return ResponseEntity.noContent().build();
    }
}
