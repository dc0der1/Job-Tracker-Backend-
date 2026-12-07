package com.example.jobTracker.repositories;

import com.example.jobTracker.entities.DocumentEntity;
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
public interface IDocumentRepository extends JpaRepository<DocumentEntity, UUID> {

    /** Finds a document only if its folder belongs to the given user. */
    Optional<DocumentEntity> findByIdAndFolderUserId(UUID id, UUID userId);

    /** How many files the user has, across all their folders. */
    long countByFolderUserId(UUID userId);

    /** Bytes the user's files take up in total. */
    @Query("select coalesce(sum(d.size), 0) from DocumentEntity d where d.folder.user.id = :userId")
    long sumSizeByUserId(@Param("userId") UUID userId);

    /** Files the user can use right now (not locked by the free plan). */
    long countByFolderUserIdAndLockedFalse(UUID userId);

    long countByFolderUserIdAndLockedTrue(UUID userId);

    /** Bytes taken by the files the user can use right now. */
    @Query("select coalesce(sum(d.size), 0) from DocumentEntity d where d.folder.user.id = :userId and d.locked = false")
    long sumUnlockedSizeByUserId(@Param("userId") UUID userId);

    /** [id, size, folder id] of the user's files, oldest first. */
    @Query("select d.id, d.size, d.folder.id from DocumentEntity d where d.folder.user.id = :userId order by d.uploadedAt asc, d.id asc")
    List<Object[]> findSlotsOldestFirst(@Param("userId") UUID userId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update DocumentEntity d set d.locked = :locked where d.folder.id in (select f.id from FolderEntity f where f.user.id = :userId)")
    void setLockedForUser(@Param("userId") UUID userId, @Param("locked") boolean locked);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update DocumentEntity d set d.locked = false where d.id in :ids")
    void unlock(@Param("ids") Collection<UUID> ids);

    /** [id, storage key] of those of the given files that belong to the user. */
    @Query("select d.id, d.storageKey from DocumentEntity d where d.id in :ids and d.folder.user.id = :userId")
    List<Object[]> findOwnedKeys(@Param("ids") Collection<UUID> ids, @Param("userId") UUID userId);

    /** Where all of the user's files are in file storage (for deleting the account). */
    @Query("select d.storageKey from DocumentEntity d where d.folder.user.id = :userId")
    List<String> findStorageKeysForUser(@Param("userId") UUID userId);

    @Modifying(flushAutomatically = true)
    @Query("delete from DocumentEntity d where d.folder.id in (select f.id from FolderEntity f where f.user.id = :userId)")
    void deleteAllForUser(@Param("userId") UUID userId);

    /** Where the files in these folders are in file storage. */
    @Query("select d.storageKey from DocumentEntity d where d.folder.id in :folderIds")
    List<String> findStorageKeysInFolders(@Param("folderIds") Collection<UUID> folderIds);

    @Modifying(flushAutomatically = true)
    @Query("delete from DocumentEntity d where d.folder.id in :folderIds")
    void deleteAllInFolders(@Param("folderIds") Collection<UUID> folderIds);

    @Modifying(flushAutomatically = true)
    @Query("delete from DocumentEntity d where d.id in :ids")
    void deleteDocumentsByIds(@Param("ids") Collection<UUID> ids);

    /** Where the folder's files are in file storage. */
    @Query("select d.storageKey from DocumentEntity d where d.folder.id = :folderId")
    List<String> findStorageKeysInFolder(@Param("folderId") UUID folderId);

    @Modifying(flushAutomatically = true)
    @Query("delete from DocumentEntity d where d.folder.id = :folderId")
    void deleteAllInFolder(@Param("folderId") UUID folderId);
}
