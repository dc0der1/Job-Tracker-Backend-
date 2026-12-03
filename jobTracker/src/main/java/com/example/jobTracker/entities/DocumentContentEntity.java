package com.example.jobTracker.entities;

import jakarta.persistence.*;
import lombok.*;

import java.util.UUID;

/** The bytes of an uploaded file. Shares its id with the {@link DocumentEntity}. */
@Entity
@Table(name = "document_contents")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class DocumentContentEntity {

    /** Same value as the document's id. */
    @Id
    private UUID id;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "document_id")
    private DocumentEntity document;

    /** Mapped to bytea on PostgreSQL. */
    @Column(nullable = false, length = 10 * 1024 * 1024)
    private byte[] data;

    public DocumentContentEntity(DocumentEntity document, byte[] data) {
        this.document = document;
        this.data = data;
    }
}
