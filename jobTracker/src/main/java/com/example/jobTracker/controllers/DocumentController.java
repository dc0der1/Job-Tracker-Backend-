package com.example.jobTracker.controllers;

import com.example.jobTracker.dtos.BulkDeleteRequest;
import com.example.jobTracker.dtos.CompleteUploadRequest;
import com.example.jobTracker.dtos.DocumentResponse;
import com.example.jobTracker.dtos.MoveDocumentRequest;
import com.example.jobTracker.dtos.SignedUrlResponse;
import com.example.jobTracker.dtos.StartUploadRequest;
import com.example.jobTracker.entities.DocumentEntity;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.services.DocumentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/api/document")
@RequiredArgsConstructor
public class DocumentController {

    private final DocumentService documentService;

    /**
     * Step 1 of an upload: checks the file's name and size and returns a signed
     * URL the browser PUTs the file to (it never passes through this API).
     */
    @PostMapping("/upload-url")
    public ResponseEntity<SignedUrlResponse> startUpload(
            @RequestBody @Valid StartUploadRequest request,
            @AuthenticationPrincipal UserEntity user
    ) {
        return ResponseEntity.ok(documentService.startUpload(request, user));
    }

    /** Step 2: checks the uploaded file and saves it in the folder. */
    @PostMapping("/complete")
    public ResponseEntity<DocumentResponse> completeUpload(
            @RequestBody @Valid CompleteUploadRequest request,
            @AuthenticationPrincipal UserEntity user
    ) {
        DocumentEntity document = documentService.completeUpload(request, user);
        return ResponseEntity.created(URI.create("/api/document/" + document.getId() + "/download-url"))
                .body(DocumentResponse.fromModel(document));
    }

    /** A link to the file that works for a few minutes: PDFs open in the browser, DOCX files download. */
    @GetMapping("/{documentId}/download-url")
    public ResponseEntity<SignedUrlResponse> getDownloadUrl(
            @PathVariable UUID documentId,
            @AuthenticationPrincipal UserEntity user
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(documentService.getDownloadUrl(documentId, user));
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

    /** Deletes several files at once, locked ones too. All or nothing. */
    @PostMapping("/delete")
    public ResponseEntity<?> deleteMany(
            @RequestBody @Valid BulkDeleteRequest request,
            @AuthenticationPrincipal UserEntity user
    ) {
        documentService.deleteDocuments(request.ids(), user);
        return ResponseEntity.noContent().build();
    }
}
