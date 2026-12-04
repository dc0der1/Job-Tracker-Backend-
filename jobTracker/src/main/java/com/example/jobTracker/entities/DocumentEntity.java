package com.example.jobTracker.entities;

import org.hibernate.annotations.ColumnDefault;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

/**
 * An uploaded file's details. The bytes are in file storage (Cloudflare R2)
 * under {@link #storageKey}.
 */
@Entity
@Table(name = "documents")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocumentEntity {

    /** Chosen before the upload starts, so the browser can upload under it. */
    @Id
    @Builder.Default
    private UUID id = UUID.randomUUID();

    /** Where the bytes are in file storage. */
    @Column(nullable = false, length = 200)
    private String storageKey;

    @Column(nullable = false, length = 255)
    private String fileName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private DocumentType type;

    /** Size in bytes. */
    private long size;

    @Column(nullable = false, updatable = false)
    @Builder.Default
    private Instant uploadedAt = Instant.now();

    /**
     * Locked on the free plan: kept, and listed, but not usable until the
     * account has Premium again (see PlanLockService). Deleting is always allowed.
     * The default fills existing rows when the column is added.
     */
    @Builder.Default
    @ColumnDefault("false")
    @Column(nullable = false)
    private boolean locked = false;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "folder_id", nullable = false)
    private FolderEntity folder;
}
