package com.example.jobTracker.entities;

import org.hibernate.annotations.ColumnDefault;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** A user's folder of documents (CVs, personal letters). */
@Entity
@Table(name = "document_folders")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FolderEntity {

    @Id
    private final UUID id = UUID.randomUUID();

    @Column(nullable = false, length = 50)
    private String name;

    @Column(nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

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
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity user;

    /**
     * The folder's documents (details only; the files are in file storage).
     * Deleting a folder deletes them with bulk queries in the service, so no
     * cascade here.
     */
    @Builder.Default
    @OneToMany(mappedBy = "folder")
    @OrderBy("uploadedAt DESC")
    private List<DocumentEntity> documents = new ArrayList<>();
}
