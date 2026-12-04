package com.example.jobTracker.repositories;

import com.example.jobTracker.entities.FolderEntity;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface IFolderRepository extends JpaRepository<FolderEntity, UUID> {

    /** The user's folders, oldest first, with their documents' details. */
    @EntityGraph(attributePaths = "documents")
    List<FolderEntity> findAllByUserIdOrderByCreatedAtAsc(UUID userId);

    long countByUserId(UUID userId);

    /** Finds a folder only if it belongs to the given user. */
    Optional<FolderEntity> findByIdAndUserId(UUID id, UUID userId);

    @Modifying(flushAutomatically = true)
    @Query("delete from FolderEntity f where f.id = :folderId")
    void deleteFolderById(@Param("folderId") UUID folderId);
}
