package com.example.jobTracker.dtos;

import com.example.jobTracker.entities.DocumentEntity;
import com.example.jobTracker.entities.DocumentType;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class DocumentResponse {

    private UUID documentId;
    private UUID folderId;
    private String fileName;
    private DocumentType type;
    /** Size in bytes. */
    private long size;
    private Instant uploadedAt;
    /** Beyond the free plan's limits: can only be deleted. */
    private boolean locked;

    public static DocumentResponse fromModel(DocumentEntity document) {
        return new DocumentResponse(
                document.getId(),
                document.getFolder().getId(),
                document.getFileName(),
                document.getType(),
                document.getSize(),
                document.getUploadedAt(),
                document.isLocked()
        );
    }
}
