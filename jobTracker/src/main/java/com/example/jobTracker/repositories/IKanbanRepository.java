package com.example.jobTracker.repositories;

import com.example.jobTracker.entities.KanbanEntity;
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
public interface IKanbanRepository extends JpaRepository<KanbanEntity, UUID> {

    List<KanbanEntity> findAllByUserId(UUID userId);

    long countByUserId(UUID userId);

    /** Boards the user can use right now (not locked by the free plan). */
    long countByUserIdAndLockedFalse(UUID userId);

    long countByUserIdAndLockedTrue(UUID userId);

    /** Ids of the user's boards, oldest first (boards without a date count as oldest). */
    @Query("select k.id from kanbans k where k.user.id = :userId order by k.createdAt asc nulls first, k.id asc")
    List<UUID> findIdsOldestFirst(@Param("userId") UUID userId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update kanbans k set k.locked = :locked where k.user.id = :userId")
    void setLockedForUser(@Param("userId") UUID userId, @Param("locked") boolean locked);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update kanbans k set k.locked = false where k.id in :ids")
    void unlock(@Param("ids") Collection<UUID> ids);

    /** Those of the given boards that belong to the user. */
    List<KanbanEntity> findAllByIdInAndUserId(Collection<UUID> ids, UUID userId);

    /** Finds a board only if it is owned by the given user. */
    Optional<KanbanEntity> findByIdAndUserId(UUID id, UUID userId);
}
