package com.example.jobTracker.repositories;

import com.example.jobTracker.entities.DocumentEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface IDocumentRepository extends JpaRepository<DocumentEntity, UUID> {

    /** Finds a document only if its folder belongs to the given user. */
    Optional<DocumentEntity> findByIdAndFolderUserId(UUID id, UUID userId);

    @Modifying(flushAutomatically = true)
    @Query("delete from DocumentEntity d where d.folder.id = :folderId")
    void deleteAllInFolder(@Param("folderId") UUID folderId);
}
