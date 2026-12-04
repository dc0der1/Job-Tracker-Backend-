package com.example.jobTracker.controllers;

import com.example.jobTracker.dtos.BulkDeleteRequest;
import com.example.jobTracker.dtos.FolderNameRequest;
import com.example.jobTracker.dtos.FolderResponse;
import com.example.jobTracker.entities.FolderEntity;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.services.DocumentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/api/folder")
@RequiredArgsConstructor
public class FolderController {

    private final DocumentService documentService;

    /** The user's folders, oldest first, each with its documents' details. */
    @GetMapping
    public ResponseEntity<?> getFolders(@AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.ok(documentService.getFolders(user).stream()
                .map(FolderResponse::fromModel)
                .toList());
    }

    @PostMapping("/create")
    public ResponseEntity<?> createFolder(
            @RequestBody @Valid FolderNameRequest request,
            @AuthenticationPrincipal UserEntity user
    ) {
        FolderEntity folder = documentService.createFolder(request, user);
        return ResponseEntity.created(URI.create("/api/folder/" + folder.getId()))
                .body(FolderResponse.fromModel(folder));
    }

    @PatchMapping("/{folderId}")
    public ResponseEntity<?> renameFolder(
            @PathVariable UUID folderId,
            @RequestBody @Valid FolderNameRequest request,
            @AuthenticationPrincipal UserEntity user
    ) {
        return ResponseEntity.ok(FolderResponse.fromModel(documentService.renameFolder(folderId, request, user)));
    }

    /** Deletes the folder and its documents. */
    @DeleteMapping("/{folderId}")
    public ResponseEntity<?> deleteFolder(
            @PathVariable UUID folderId,
            @AuthenticationPrincipal UserEntity user
    ) {
        documentService.deleteFolder(folderId, user);
        return ResponseEntity.noContent().build();
    }

    /** Deletes several folders (with their files) at once, locked ones too. All or nothing. */
    @PostMapping("/delete")
    public ResponseEntity<?> deleteMany(
            @RequestBody @Valid BulkDeleteRequest request,
            @AuthenticationPrincipal UserEntity user
    ) {
        documentService.deleteFolders(request.ids(), user);
        return ResponseEntity.noContent().build();
    }
}
