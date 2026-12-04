package com.example.jobTracker.repositories;

import com.example.jobTracker.entities.DocumentEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface IDocumentRepository extends JpaRepository<DocumentEntity, UUID> {

    /** Finds a document only if its folder belongs to the given user. */
    Optional<DocumentEntity> findByIdAndFolderUserId(UUID id, UUID userId);

    /** How many files the user has, across all their folders. */
    long countByFolderUserId(UUID userId);

    /** Bytes the user's files take up in total. */
    @Query("select coalesce(sum(d.size), 0) from DocumentEntity d where d.folder.user.id = :userId")
    long sumSizeByUserId(@Param("userId") UUID userId);

    /** Where the folder's files are in file storage. */
    @Query("select d.storageKey from DocumentEntity d where d.folder.id = :folderId")
    List<String> findStorageKeysInFolder(@Param("folderId") UUID folderId);

    @Modifying(flushAutomatically = true)
    @Query("delete from DocumentEntity d where d.folder.id = :folderId")
    void deleteAllInFolder(@Param("folderId") UUID folderId);
}
