package com.example.jobTracker.repositories;

import com.example.jobTracker.entities.FolderEntity;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface IFolderRepository extends JpaRepository<FolderEntity, UUID> {

    /** The user's folders, oldest first, with their documents' details. */
    @EntityGraph(attributePaths = "documents")
    List<FolderEntity> findAllByUserIdOrderByCreatedAtAsc(UUID userId);

    long countByUserId(UUID userId);

    /** Folders the user can use right now (not locked by the free plan). */
    long countByUserIdAndLockedFalse(UUID userId);

    long countByUserIdAndLockedTrue(UUID userId);

    @Query("select f.id from FolderEntity f where f.user.id = :userId order by f.createdAt asc, f.id asc")
    List<UUID> findIdsOldestFirst(@Param("userId") UUID userId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update FolderEntity f set f.locked = :locked where f.user.id = :userId")
    void setLockedForUser(@Param("userId") UUID userId, @Param("locked") boolean locked);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update FolderEntity f set f.locked = false where f.id in :ids")
    void unlock(@Param("ids") Collection<UUID> ids);

    /** Those of the given folders that belong to the user. */
    @Query("select f.id from FolderEntity f where f.id in :ids and f.user.id = :userId")
    List<UUID> findOwnedIds(@Param("ids") Collection<UUID> ids, @Param("userId") UUID userId);

    @Modifying(flushAutomatically = true)
    @Query("delete from FolderEntity f where f.user.id = :userId")
    void deleteAllForUser(@Param("userId") UUID userId);

    @Modifying(flushAutomatically = true)
    @Query("delete from FolderEntity f where f.id in :ids")
    void deleteFoldersByIds(@Param("ids") Collection<UUID> ids);

    /** Finds a folder only if it belongs to the given user. */
    Optional<FolderEntity> findByIdAndUserId(UUID id, UUID userId);

    @Modifying(flushAutomatically = true)
    @Query("delete from FolderEntity f where f.id = :folderId")
    void deleteFolderById(@Param("folderId") UUID folderId);
}
