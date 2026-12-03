package com.example.jobTracker.entities;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** The file types that can be uploaded. */
@Getter
@RequiredArgsConstructor
public enum DocumentType {
    PDF("application/pdf", ".pdf"),
    DOCX("application/vnd.openxmlformats-officedocument.wordprocessingml.document", ".docx");

    private final String contentType;
    private final String extension;

}
