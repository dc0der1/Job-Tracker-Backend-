package com.example.jobTracker.dtos;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

/** Body for moving a document to another of the user's folders. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class MoveDocumentRequest {

    @NotNull(message = "Folder id cannot be empty")
    private UUID folderId;
}
