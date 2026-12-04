package com.example.jobTracker.dtos;

import com.example.jobTracker.entities.DocumentEntity;
import com.example.jobTracker.entities.FolderEntity;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class FolderResponse {

    private UUID folderId;
    private String name;
    private Instant createdAt;
    /** Beyond the free plan's limits: can only be deleted. */
    private boolean locked;
    /** Newest first. */
    private List<DocumentResponse> documents;

    public static FolderResponse fromModel(FolderEntity folder) {
        List<DocumentResponse> documents = folder.getDocuments() == null
                ? List.of()
                : folder.getDocuments().stream()
                        .sorted(Comparator.comparing(DocumentEntity::getUploadedAt).reversed())
                        .map(DocumentResponse::fromModel)
                        .toList();
        return new FolderResponse(folder.getId(), folder.getName(), folder.getCreatedAt(), folder.isLocked(), documents);
    }
}
