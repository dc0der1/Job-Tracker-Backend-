package com.example.jobTracker.dtos;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

/**
 * Body for starting an upload: the file's name and size, so they can be checked
 * before the browser sends the file to storage. The name and size are checked by
 * DocumentService, which reports problems as {"file": message}.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class StartUploadRequest {

    @NotNull(message = "Folder id cannot be empty")
    private UUID folderId;

    private String fileName;

    /** In bytes. */
    private long size;
}
