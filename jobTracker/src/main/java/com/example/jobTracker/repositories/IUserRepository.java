package com.example.jobTracker.repositories;

import com.example.jobTracker.entities.UserEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface IUserRepository extends JpaRepository<UserEntity, UUID> {

    Optional<UserEntity> findByEmail(String email);

    Optional<UserEntity> findByEmailIgnoreCase(String email);

    Optional<UserEntity> findByGoogleSubject(String googleSubject);

    /** Records the free plan's lock state without merging the whole (possibly detached) user. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update users u set u.locksAppliedAt = :at, u.freeChoiceUsed = :used where u.id = :id")
    void setLockState(@Param("id") UUID id, @Param("at") Instant locksAppliedAt, @Param("used") boolean freeChoiceUsed);
}
