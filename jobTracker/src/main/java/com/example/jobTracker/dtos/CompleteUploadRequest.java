package com.example.jobTracker.dtos;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

/** Body for saving a file the browser has uploaded with an upload URL. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CompleteUploadRequest {

    /** From the upload URL response. */
    @NotNull(message = "Document id cannot be empty")
    private UUID documentId;

    @NotNull(message = "Folder id cannot be empty")
    private UUID folderId;

    private String fileName;
}
